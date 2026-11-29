-- V10: documento de identidad (DNI, CE, pasaporte), horarios por aula, lista diaria
-- con cierre automático, bitácora encadenada y panel de marcado con inactividad.

-- Documento: el número es único en toda la tabla (sin importar el tipo) y el tipo se deduce del formato.
ALTER TABLE alumno DROP CONSTRAINT alumno_dni_check;
ALTER TABLE alumno ALTER COLUMN dni TYPE VARCHAR(12);
ALTER TABLE alumno ADD CONSTRAINT ck_alumno_documento CHECK (
       (tipo_documento = 'DNI' AND dni ~ '^[0-9]{8}$')
    OR (tipo_documento = 'CE' AND dni ~ '^[0-9]{9}$')
    OR (tipo_documento = 'PASAPORTE' AND dni ~ '^[A-Z0-9]{6,12}$'));

ALTER TABLE alumno ADD COLUMN tipo_documento VARCHAR(10) NOT NULL DEFAULT 'DNI'
    CHECK (tipo_documento IN ('DNI', 'CE', 'PASAPORTE'));

CREATE FUNCTION alumno_documento_tipo() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    NEW.dni := upper(btrim(NEW.dni));
    NEW.tipo_documento := CASE WHEN NEW.dni ~ '^[0-9]{8}$' THEN 'DNI'
                               WHEN NEW.dni ~ '^[0-9]{9}$' THEN 'CE'
                               ELSE 'PASAPORTE' END;
    RETURN NEW;
END $$;

CREATE TRIGGER alumno_documento_tipo BEFORE INSERT OR UPDATE OF dni ON alumno
    FOR EACH ROW EXECUTE FUNCTION alumno_documento_tipo();

-- Horarios: qué curso se dicta en cada aula, qué día y a qué hora.
-- dia_semana sigue ISO: 1 = lunes ... 7 = domingo.
CREATE TABLE horario (
    id UUID PRIMARY KEY,
    aula_id UUID NOT NULL REFERENCES aula(id),
    dia_semana INT NOT NULL CHECK (dia_semana BETWEEN 1 AND 7),
    hora_inicio TIME NOT NULL,
    hora_fin TIME NOT NULL,
    curso VARCHAR(120) NOT NULL,
    creado_en TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (hora_fin > hora_inicio)
);
CREATE INDEX idx_horario_aula_dia ON horario (aula_id, dia_semana);

-- Una lista (aula + día) está cerrada cuando el día tiene horario y ya terminó
-- el último bloque de ese día. Fecha y hora en la zona de la academia (Lima).
CREATE FUNCTION lista_cerrada(p_aula UUID, p_fecha DATE) RETURNS BOOLEAN
LANGUAGE sql STABLE AS $$
    SELECT EXISTS (SELECT 1 FROM horario h
                    WHERE h.aula_id = p_aula AND h.dia_semana = CAST(EXTRACT(ISODOW FROM p_fecha) AS int))
       AND NOT EXISTS (SELECT 1 FROM horario h
                        WHERE h.aula_id = p_aula AND h.dia_semana = CAST(EXTRACT(ISODOW FROM p_fecha) AS int)
                          AND (p_fecha > CAST(now() AT TIME ZONE 'America/Lima' AS date)
                               OR (p_fecha = CAST(now() AT TIME ZONE 'America/Lima' AS date)
                                   AND CAST(now() AT TIME ZONE 'America/Lima' AS time) < h.hora_fin)))
$$;

-- Bitácora encadenada: cada fila guarda el hash de la anterior, calculado en la base.
ALTER TABLE bitacora ADD COLUMN hash_previo VARCHAR(64);
ALTER TABLE bitacora ADD COLUMN hash VARCHAR(64);

CREATE FUNCTION bitacora_calcular(p_previo VARCHAR, b bitacora) RETURNS VARCHAR
LANGUAGE sql IMMUTABLE AS $$
    SELECT encode(sha256(convert_to(concat_ws('|',
               coalesce(p_previo, ''),
               to_char(b.fecha AT TIME ZONE 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS.US'),
               coalesce(b.usuario_id::text, ''), b.usuario, coalesce(b.rol, ''), b.accion, b.entidad,
               coalesce(b.entidad_id, ''), b.descripcion, coalesce(b.antes::text, ''), coalesce(b.despues::text, ''),
               coalesce(b.ip, '')), 'UTF8')), 'hex')
$$;

CREATE FUNCTION bitacora_encadenar() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE previo VARCHAR(64);
BEGIN
    -- Un solo insertador a la vez: así cada fila enlaza con la última confirmada.
    PERFORM pg_advisory_xact_lock(7001);
    SELECT hash INTO previo FROM bitacora ORDER BY id DESC LIMIT 1;
    NEW.hash_previo := previo;
    NEW.hash := bitacora_calcular(previo, NEW);
    RETURN NEW;
END $$;

CREATE TRIGGER bitacora_cadena BEFORE INSERT ON bitacora
    FOR EACH ROW EXECUTE FUNCTION bitacora_encadenar();

-- Panel de marcado: última marca o apertura, para bloquearlo tras 15 minutos sin uso.
ALTER TABLE sesion_renovacion ADD COLUMN panel_ultimo TIMESTAMPTZ;
