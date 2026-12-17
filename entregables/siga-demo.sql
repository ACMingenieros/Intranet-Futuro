-- SIGA: crea el esquema actual y carga datos de demostración ficticios en la base seleccionada.
-- Ejecutar conectado a la base que Hestia ya creó:
--   psql -U <usuario_app> -d <base_existente> -v ON_ERROR_STOP=1 -f siga-demo.sql
-- No crea ni cambia de base de datos. El superadministrador se crea al iniciar la API
-- mediante BOOTSTRAP_ADMIN_LOGIN y BOOTSTRAP_ADMIN_PASSWORD.
-- La base seleccionada debe estar vacía.

-- ===== Aplicación de migración V1__identity_and_sedes.sql =====
CREATE TABLE usuario (
    id UUID PRIMARY KEY,
    email VARCHAR(254) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    rol VARCHAR(30) NOT NULL,
    activo BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE sede (
    id UUID PRIMARY KEY,
    codigo VARCHAR(20) NOT NULL UNIQUE,
    nombre VARCHAR(120) NOT NULL,
    activo BOOLEAN NOT NULL DEFAULT TRUE
);

-- ===== Aplicación de migración V2__refresh_sessions.sql =====
CREATE TABLE sesion_renovacion (
    id UUID PRIMARY KEY,
    usuario_id UUID NOT NULL REFERENCES usuario(id),
    token_hash CHAR(64) NOT NULL UNIQUE,
    vence_en TIMESTAMPTZ NOT NULL,
    revocado_en TIMESTAMPTZ
);

CREATE INDEX idx_sesion_renovacion_usuario ON sesion_renovacion(usuario_id);

-- ===== Aplicación de migración V3__refresh_token_hash_varchar.sql =====
ALTER TABLE sesion_renovacion ALTER COLUMN token_hash TYPE VARCHAR(64);


-- ===== Aplicación de migración V4__usuario_sede.sql =====
CREATE TABLE usuario_sede (
    id UUID PRIMARY KEY,
    usuario_id UUID NOT NULL REFERENCES usuario(id),
    sede_id UUID NOT NULL REFERENCES sede(id),
    asignado_en TIMESTAMPTZ NOT NULL,
    revocado_en TIMESTAMPTZ
);

CREATE UNIQUE INDEX uq_usuario_sede_vigente ON usuario_sede(usuario_id, sede_id)
    WHERE revocado_en IS NULL;
CREATE INDEX idx_usuario_sede_sede ON usuario_sede(sede_id);


-- ===== Aplicación de migración V5__usuario_sede_actores.sql =====
ALTER TABLE usuario_sede
    ADD COLUMN asignado_por UUID REFERENCES usuario(id),
    ADD COLUMN revocado_por UUID REFERENCES usuario(id);


-- ===== Aplicación de migración V6__personas_familias_matriculas.sql =====
CREATE TABLE persona (
    id UUID PRIMARY KEY,
    dni VARCHAR(20) NOT NULL UNIQUE,
    nombres VARCHAR(120) NOT NULL,
    apellidos VARCHAR(120) NOT NULL
);

ALTER TABLE usuario ADD COLUMN persona_id UUID UNIQUE REFERENCES persona(id);

CREATE TABLE estudiante (
    id UUID PRIMARY KEY,
    persona_id UUID NOT NULL UNIQUE REFERENCES persona(id)
);

CREATE TABLE apoderado (
    id UUID PRIMARY KEY,
    persona_id UUID NOT NULL UNIQUE REFERENCES persona(id)
);

CREATE TABLE estudiante_apoderado (
    id UUID PRIMARY KEY,
    estudiante_id UUID NOT NULL REFERENCES estudiante(id),
    apoderado_id UUID NOT NULL REFERENCES apoderado(id),
    activo BOOLEAN NOT NULL DEFAULT TRUE,
    UNIQUE(estudiante_id, apoderado_id)
);

CREATE TABLE periodo_academico (
    id UUID PRIMARY KEY,
    codigo VARCHAR(30) NOT NULL UNIQUE,
    nombre VARCHAR(120) NOT NULL
);

CREATE TABLE ciclo (
    id UUID PRIMARY KEY,
    codigo VARCHAR(30) NOT NULL UNIQUE,
    nombre VARCHAR(120) NOT NULL
);

CREATE TABLE matricula (
    id UUID PRIMARY KEY,
    estudiante_id UUID NOT NULL REFERENCES estudiante(id),
    periodo_id UUID NOT NULL REFERENCES periodo_academico(id),
    ciclo_id UUID NOT NULL REFERENCES ciclo(id),
    sede_id UUID NOT NULL REFERENCES sede(id),
    estado VARCHAR(20) NOT NULL,
    creado_en TIMESTAMPTZ NOT NULL
);

CREATE UNIQUE INDEX uq_matricula_activa ON matricula(estudiante_id, periodo_id, ciclo_id)
    WHERE estado = 'ACTIVA';
CREATE INDEX idx_matricula_estudiante ON matricula(estudiante_id);


-- ===== Aplicación de migración V7__grupos_clases_asistencias.sql =====
CREATE TABLE grupo (
    id UUID PRIMARY KEY,
    sede_id UUID NOT NULL REFERENCES sede(id),
    periodo_id UUID NOT NULL REFERENCES periodo_academico(id),
    ciclo_id UUID NOT NULL REFERENCES ciclo(id),
    codigo VARCHAR(30) NOT NULL,
    nombre VARCHAR(120) NOT NULL,
    UNIQUE(sede_id, periodo_id, ciclo_id, codigo)
);

ALTER TABLE matricula ADD COLUMN grupo_id UUID REFERENCES grupo(id);
CREATE INDEX idx_matricula_grupo ON matricula(grupo_id) WHERE estado = 'ACTIVA';

CREATE TABLE clase (
    id UUID PRIMARY KEY,
    grupo_id UUID NOT NULL REFERENCES grupo(id),
    inicio TIMESTAMPTZ NOT NULL,
    fin TIMESTAMPTZ NOT NULL,
    tolerancia_minutos INTEGER NOT NULL CHECK(tolerancia_minutos BETWEEN 0 AND 120),
    metodo VARCHAR(10) NOT NULL CHECK(metodo IN ('QR', 'LISTA')),
    estado VARCHAR(12) NOT NULL CHECK(estado IN ('PENDIENTE', 'CERRADA')),
    cerrada_por UUID REFERENCES usuario(id),
    cerrada_en TIMESTAMPTZ,
    CHECK(fin > inicio),
    UNIQUE(grupo_id, inicio)
);

CREATE TABLE credencial_qr (
    id UUID PRIMARY KEY,
    estudiante_id UUID NOT NULL REFERENCES estudiante(id),
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    emitida_en TIMESTAMPTZ NOT NULL,
    revocada_en TIMESTAMPTZ
);
CREATE UNIQUE INDEX uq_credencial_qr_activa ON credencial_qr(estudiante_id) WHERE revocada_en IS NULL;

CREATE TABLE clase_matricula (
    id UUID PRIMARY KEY,
    clase_id UUID NOT NULL REFERENCES clase(id),
    matricula_id UUID NOT NULL REFERENCES matricula(id),
    UNIQUE(clase_id, matricula_id)
);

CREATE TABLE asistencia (
    id UUID PRIMARY KEY,
    clase_id UUID NOT NULL REFERENCES clase(id),
    matricula_id UUID NOT NULL REFERENCES matricula(id),
    estado VARCHAR(10) NOT NULL CHECK(estado IN ('PRESENTE', 'TARDE', 'FALTA')),
    registrada_en TIMESTAMPTZ NOT NULL,
    registrada_por UUID NOT NULL REFERENCES usuario(id),
    UNIQUE(clase_id, matricula_id)
);


-- ===== Aplicación de migración V8__intranet_academia.sql =====
-- Dominio de la intranet. No borra tablas anteriores: quedan sin uso.

ALTER TABLE usuario RENAME COLUMN email TO login;
ALTER TABLE usuario ADD COLUMN nombre VARCHAR(160);
ALTER TABLE usuario ADD COLUMN debe_cambiar_clave BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE usuario ADD COLUMN creado_en TIMESTAMPTZ NOT NULL DEFAULT now();
UPDATE usuario SET nombre = login;
ALTER TABLE usuario ALTER COLUMN nombre SET NOT NULL;
UPDATE usuario SET rol = 'SUPERADMIN' WHERE rol = 'ADMIN';
UPDATE usuario SET rol = 'AUXILIAR', activo = FALSE
 WHERE rol NOT IN ('SUPERADMIN', 'DIRECTOR', 'SECRETARIA', 'AUXILIAR');
ALTER TABLE usuario ADD CONSTRAINT ck_usuario_rol
    CHECK (rol IN ('SUPERADMIN', 'DIRECTOR', 'SECRETARIA', 'AUXILIAR'));
CREATE UNIQUE INDEX uq_usuario_login ON usuario (lower(login));

ALTER TABLE sesion_renovacion ADD COLUMN token_anterior VARCHAR(64);
ALTER TABLE sesion_renovacion ADD COLUMN rotado_en TIMESTAMPTZ;
ALTER TABLE sesion_renovacion ADD COLUMN panel_aulas TEXT;
UPDATE sesion_renovacion SET revocado_en = now() WHERE revocado_en IS NULL;
CREATE INDEX idx_sesion_hash ON sesion_renovacion (token_hash);
CREATE INDEX idx_sesion_anterior ON sesion_renovacion (token_anterior);

CREATE TABLE ciclo_academico (
    id UUID PRIMARY KEY,
    nombre VARCHAR(80) NOT NULL,
    inicio DATE NOT NULL,
    fin DATE NOT NULL,
    activo BOOLEAN NOT NULL DEFAULT TRUE,
    demo BOOLEAN NOT NULL DEFAULT FALSE,
    CHECK (fin >= inicio)
);
CREATE UNIQUE INDEX uq_ciclo_nombre ON ciclo_academico (lower(nombre));

CREATE TABLE aula (
    id UUID PRIMARY KEY,
    nombre VARCHAR(80) NOT NULL,
    ciclo_id UUID REFERENCES ciclo_academico(id),
    hora_entrada TIME NOT NULL,
    tolerancia_min INT NOT NULL DEFAULT 10 CHECK (tolerancia_min BETWEEN 0 AND 180),
    activa BOOLEAN NOT NULL DEFAULT TRUE,
    demo BOOLEAN NOT NULL DEFAULT FALSE
);
CREATE UNIQUE INDEX uq_aula_nombre ON aula (lower(nombre));

CREATE TABLE usuario_aula (
    usuario_id UUID NOT NULL REFERENCES usuario(id),
    aula_id UUID NOT NULL REFERENCES aula(id) ON DELETE CASCADE,
    PRIMARY KEY (usuario_id, aula_id)
);
-- usuario_sede (V4) queda sin uso.

CREATE TABLE alumno (
    id UUID PRIMARY KEY,
    dni VARCHAR(8) NOT NULL UNIQUE CHECK (dni ~ '^[0-9]{8}$'),
    nombres VARCHAR(100) NOT NULL,
    apellidos VARCHAR(100) NOT NULL,
    carrera VARCHAR(80),
    condicion VARCHAR(20) NOT NULL CHECK (condicion IN ('CPU', 'Pre', 'Colegiales')),
    aula_id UUID NOT NULL REFERENCES aula(id),
    telefono VARCHAR(20),
    estado VARCHAR(12) NOT NULL CHECK (estado IN ('ACTIVA', 'PENDIENTE', 'RETIRADA')),
    fecha_alta DATE NOT NULL,
    activo_desde DATE,
    retirado_en DATE,
    mensualidad NUMERIC(10, 2) CHECK (mensualidad >= 0),
    dia_pago INT CHECK (dia_pago BETWEEN 1 AND 31),
    cobro_desde DATE,
    demo BOOLEAN NOT NULL DEFAULT FALSE,
    creado_en TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_alumno_aula ON alumno (aula_id);

CREATE TABLE alumno_aula (
    alumno_id UUID NOT NULL REFERENCES alumno(id) ON DELETE CASCADE,
    aula_id UUID NOT NULL REFERENCES aula(id),
    desde DATE NOT NULL,
    PRIMARY KEY (alumno_id, desde)
);

CREATE VIEW v_tramo_aula AS
SELECT alumno_id, aula_id, desde,
       lead(desde) OVER (PARTITION BY alumno_id ORDER BY desde) AS hasta
  FROM alumno_aula;

CREATE TABLE familiar (
    id UUID PRIMARY KEY,
    dni VARCHAR(8),
    nombres VARCHAR(100) NOT NULL,
    apellidos VARCHAR(100) NOT NULL,
    telefono VARCHAR(20),
    parentesco VARCHAR(30) NOT NULL
);

CREATE TABLE familiar_alumno (
    familiar_id UUID NOT NULL REFERENCES familiar(id) ON DELETE CASCADE,
    alumno_id UUID NOT NULL REFERENCES alumno(id) ON DELETE CASCADE,
    PRIMARY KEY (familiar_id, alumno_id)
);

CREATE TABLE marca (
    id UUID PRIMARY KEY,
    alumno_id UUID NOT NULL REFERENCES alumno(id) ON DELETE CASCADE,
    aula_id UUID NOT NULL REFERENCES aula(id),
    fecha DATE NOT NULL,
    hora TIME NOT NULL,
    estado VARCHAR(10) NOT NULL CHECK (estado IN ('ASISTIO', 'TARDANZA')),
    origen VARCHAR(10) NOT NULL CHECK (origen IN ('PANEL', 'MANUAL')),
    registrado_por UUID REFERENCES usuario(id),
    creado_en TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (alumno_id, fecha)
);
CREATE INDEX idx_marca_fecha ON marca (fecha, aula_id);

CREATE TABLE justificacion (
    id UUID PRIMARY KEY,
    alumno_id UUID NOT NULL REFERENCES alumno(id) ON DELETE CASCADE,
    fecha DATE NOT NULL,
    motivo VARCHAR(300) NOT NULL,
    estado VARCHAR(10) NOT NULL CHECK (estado IN ('PENDIENTE', 'APROBADA', 'RECHAZADA')),
    creado_por UUID REFERENCES usuario(id),
    creado_en TIMESTAMPTZ NOT NULL DEFAULT now(),
    resuelto_por UUID REFERENCES usuario(id),
    resuelto_en TIMESTAMPTZ
);
CREATE UNIQUE INDEX uq_justificacion_vigente ON justificacion (alumno_id, fecha) WHERE estado <> 'RECHAZADA';

CREATE TABLE curso (
    id UUID PRIMARY KEY,
    nombre VARCHAR(80) NOT NULL,
    activo BOOLEAN NOT NULL DEFAULT TRUE
);
CREATE UNIQUE INDEX uq_curso_nombre ON curso (lower(nombre));

INSERT INTO curso (id, nombre)
SELECT gen_random_uuid(), n FROM unnest(ARRAY[
    'Aritmética', 'Álgebra', 'Geometría', 'Trigonometría', 'Razonamiento Matemático',
    'Razonamiento Verbal', 'Lenguaje', 'Literatura', 'Física', 'Química', 'Biología',
    'Historia del Perú', 'Historia Universal', 'Geografía', 'Economía', 'Filosofía',
    'Psicología', 'Educación Cívica']) AS n;

CREATE TABLE matadero (
    id UUID PRIMARY KEY,
    fecha DATE NOT NULL,
    titulo VARCHAR(160) NOT NULL,
    estado VARCHAR(10) NOT NULL CHECK (estado IN ('ABIERTO', 'CERRADO')),
    creado_por UUID REFERENCES usuario(id),
    creado_en TIMESTAMPTZ NOT NULL DEFAULT now(),
    demo BOOLEAN NOT NULL DEFAULT FALSE
);
CREATE INDEX idx_matadero_fecha ON matadero (fecha);

CREATE TABLE matadero_aula (
    matadero_id UUID NOT NULL REFERENCES matadero(id) ON DELETE CASCADE,
    aula_id UUID NOT NULL REFERENCES aula(id) ON DELETE CASCADE,
    PRIMARY KEY (matadero_id, aula_id)
);

CREATE TABLE pregunta (
    matadero_id UUID NOT NULL REFERENCES matadero(id) ON DELETE CASCADE,
    numero INT NOT NULL CHECK (numero BETWEEN 1 AND 50),
    curso_id UUID NOT NULL REFERENCES curso(id),
    enunciado VARCHAR(1000),
    correcta VARCHAR(1) NOT NULL CHECK (correcta IN ('A', 'B', 'C', 'D', 'E')),
    puntos NUMERIC(7, 2) NOT NULL CHECK (puntos >= 0),
    penalidad NUMERIC(7, 2) NOT NULL DEFAULT 0 CHECK (penalidad >= 0),
    PRIMARY KEY (matadero_id, numero)
);

CREATE TABLE hoja_respuesta (
    matadero_id UUID NOT NULL REFERENCES matadero(id) ON DELETE CASCADE,
    alumno_id UUID NOT NULL REFERENCES alumno(id) ON DELETE CASCADE,
    respuestas VARCHAR(50) NOT NULL CHECK (respuestas ~ '^[A-E-]+$'),
    version INT NOT NULL DEFAULT 1,
    actualizado_por UUID REFERENCES usuario(id),
    actualizado_en TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (matadero_id, alumno_id)
);

-- Única fórmula de la nota: la usan pantallas, fichas, exportaciones y bitácora.
CREATE VIEW v_nota AS
SELECT h.matadero_id, h.alumno_id,
       sum(CASE WHEN substr(h.respuestas, q.numero, 1) = q.correcta THEN q.puntos
                WHEN substr(h.respuestas, q.numero, 1) IN ('', '-') THEN 0
                ELSE -q.penalidad END) AS nota
  FROM hoja_respuesta h JOIN pregunta q ON q.matadero_id = h.matadero_id
 GROUP BY h.matadero_id, h.alumno_id;

CREATE TABLE cargo (
    id UUID PRIMARY KEY,
    alumno_id UUID NOT NULL REFERENCES alumno(id) ON DELETE CASCADE,
    periodo VARCHAR(7),
    concepto VARCHAR(120) NOT NULL,
    vence DATE NOT NULL,
    monto NUMERIC(10, 2) NOT NULL CHECK (monto > 0),
    anulado BOOLEAN NOT NULL DEFAULT FALSE,
    motivo_anulacion VARCHAR(300),
    creado_en TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (alumno_id, periodo)
);
CREATE INDEX idx_cargo_vence ON cargo (vence);

CREATE TABLE pago (
    id UUID PRIMARY KEY,
    cargo_id UUID NOT NULL REFERENCES cargo(id) ON DELETE CASCADE,
    fecha DATE NOT NULL,
    monto NUMERIC(10, 2) NOT NULL CHECK (monto > 0),
    medio VARCHAR(30) NOT NULL,
    referencia VARCHAR(80),
    registrado_por UUID REFERENCES usuario(id),
    creado_en TIMESTAMPTZ NOT NULL DEFAULT now(),
    anulado_en TIMESTAMPTZ,
    anulado_por UUID REFERENCES usuario(id),
    motivo_anulacion VARCHAR(300)
);
CREATE INDEX idx_pago_cargo ON pago (cargo_id);

CREATE VIEW v_cargo AS
SELECT c.*, coalesce((SELECT sum(p.monto) FROM pago p WHERE p.cargo_id = c.id AND p.anulado_en IS NULL), 0) AS pagado
  FROM cargo c;

CREATE TABLE ajustes (
    id INT PRIMARY KEY CHECK (id = 1),
    nombre_academia VARCHAR(120) NOT NULL,
    mensualidad NUMERIC(10, 2) NOT NULL CHECK (mensualidad >= 0),
    dia_pago INT NOT NULL CHECK (dia_pago BETWEEN 1 AND 31),
    dias_aviso INT NOT NULL CHECK (dias_aviso BETWEEN 0 AND 60)
);
INSERT INTO ajustes VALUES (1, 'Academia Futuro', 0, 5, 5);

CREATE TABLE bitacora (
    id BIGSERIAL PRIMARY KEY,
    fecha TIMESTAMPTZ NOT NULL DEFAULT now(),
    usuario_id UUID,
    usuario VARCHAR(254) NOT NULL,
    rol VARCHAR(30),
    accion VARCHAR(30) NOT NULL,
    entidad VARCHAR(30) NOT NULL,
    entidad_id VARCHAR(80),
    descripcion VARCHAR(600) NOT NULL,
    antes JSONB,
    despues JSONB,
    ip VARCHAR(64)
);
CREATE INDEX idx_bitacora_fecha ON bitacora (fecha);

CREATE FUNCTION bitacora_solo_agregar() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'La bitacora no se puede modificar ni borrar';
END $$;
CREATE TRIGGER bitacora_inmutable BEFORE UPDATE OR DELETE ON bitacora
    FOR EACH ROW EXECUTE FUNCTION bitacora_solo_agregar();
CREATE TRIGGER bitacora_sin_truncar BEFORE TRUNCATE ON bitacora
    FOR EACH STATEMENT EXECUTE FUNCTION bitacora_solo_agregar();


-- ===== Aplicación de migración V9__fotos_y_aula_unica.sql =====
-- Foto del alumno: el archivo vive en el disco del servidor; la base guarda su nombre.
ALTER TABLE alumno ADD COLUMN foto_archivo VARCHAR(80);


-- ===== Aplicación de migración V10__documento_horarios_bitacora.sql =====
-- V10: documento de identidad (DNI, CE, pasaporte), horarios por aula, lista diaria
-- con cierre automático, bitácora encadenada y panel de marcado con inactividad.

-- Documento: el número es único en toda la tabla (sin importar el tipo) y el tipo se deduce del formato.
ALTER TABLE alumno DROP CONSTRAINT alumno_dni_check;
ALTER TABLE alumno ALTER COLUMN dni TYPE VARCHAR(12);
ALTER TABLE alumno ADD COLUMN tipo_documento VARCHAR(10) NOT NULL DEFAULT 'DNI'
    CHECK (tipo_documento IN ('DNI', 'CE', 'PASAPORTE'));
ALTER TABLE alumno ADD CONSTRAINT ck_alumno_documento CHECK (
       (tipo_documento = 'DNI' AND dni ~ '^[0-9]{8}$')
    OR (tipo_documento = 'CE' AND dni ~ '^[0-9]{9}$')
    OR (tipo_documento = 'PASAPORTE' AND dni ~ '^[A-Z0-9]{6,12}$'));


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


-- ===== Aplicación de migración V11__condiciones_y_permisos_extra.sql =====
-- Condiciones académicas editables por el administrador (antes fijas en el código).
CREATE TABLE condicion (
    nombre VARCHAR(40) PRIMARY KEY,
    creado_en TIMESTAMPTZ NOT NULL DEFAULT now()
);
INSERT INTO condicion (nombre) VALUES ('CPU'), ('Pre'), ('Colegiales');

-- Quita la restricción CHECK fija de alumno.condicion, sin importar su nombre.
DO $$
DECLARE c record;
BEGIN
    FOR c IN SELECT conname FROM pg_constraint
              WHERE conrelid = 'alumno'::regclass AND contype = 'c'
                AND pg_get_constraintdef(oid) ILIKE '%condicion%' LOOP
        EXECUTE format('ALTER TABLE alumno DROP CONSTRAINT %I', c.conname);
    END LOOP;
END $$;
ALTER TABLE alumno ALTER COLUMN condicion TYPE VARCHAR(40);
ALTER TABLE alumno ADD CONSTRAINT alumno_condicion_fk
    FOREIGN KEY (condicion) REFERENCES condicion (nombre) ON UPDATE CASCADE;

-- Permisos adicionales concedidos por el administrador a un usuario (solo los dos de pagos).
CREATE TABLE usuario_permiso (
    usuario_id UUID NOT NULL REFERENCES usuario (id) ON DELETE CASCADE,
    permiso VARCHAR(40) NOT NULL CHECK (permiso IN ('PAGOS_GESTIONAR', 'PAGOS_VER')),
    PRIMARY KEY (usuario_id, permiso)
);


-- ===== Aplicación de migración V12__documento_elegido_y_limpieza.sql =====
-- Documento: el tipo ya no se deduce del formato; lo elige quien registra (por defecto DNI).
-- ck_alumno_documento (V10) sigue exigiendo que el número cuadre con el tipo.
DROP TRIGGER alumno_documento_tipo ON alumno;
DROP FUNCTION alumno_documento_tipo();

-- Esquema anterior a la intranet (V1-V7) que el sistema ya no usa: se elimina.
ALTER TABLE usuario DROP COLUMN persona_id;
DROP TABLE clase_matricula, asistencia, credencial_qr, matricula, clase, grupo, periodo_academico,
           estudiante_apoderado, apoderado, estudiante, usuario_sede, sede, persona, ciclo;


-- ===== Aplicación de migración V13__roles_dinamicos_y_portal_alumno.sql =====
-- V13: roles que crea el superadministrador (antes fijos en el código) y cuentas de alumno para el portal.
-- Instalación nueva: solo existe el rol Superadministrador. Instalación existente: se crean, con los mismos
-- permisos de antes, únicamente los roles que algún usuario ya tenía; nadie pierde ni gana acceso.

CREATE TABLE rol (
    id UUID PRIMARY KEY,
    nombre VARCHAR(60) NOT NULL,
    descripcion VARCHAR(300),
    -- El rol Superadministrador tiene todos los permisos; no se edita ni se elimina.
    superadmin BOOLEAN NOT NULL DEFAULT FALSE,
    creado_en TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX uq_rol_nombre ON rol (lower(nombre));
CREATE UNIQUE INDEX uq_rol_superadmin ON rol (superadmin) WHERE superadmin;

CREATE TABLE rol_permiso (
    rol_id UUID NOT NULL REFERENCES rol (id) ON DELETE CASCADE,
    permiso VARCHAR(40) NOT NULL,
    PRIMARY KEY (rol_id, permiso)
);

INSERT INTO rol (id, nombre, descripcion, superadmin)
VALUES (gen_random_uuid(), 'Superadministrador', 'Acceso total. Crea los roles y los usuarios.', TRUE);

INSERT INTO rol (id, nombre, descripcion)
SELECT gen_random_uuid(), r.nombre, r.descripcion
  FROM (VALUES ('DIRECTOR', 'Director', 'Mataderos, justificaciones, pagos (consulta), reportes y registro de actividad.'),
               ('SECRETARIA', 'Secretaría', 'Alumnos, apoderados, cobros, justificaciones y reportes.'),
               ('AUXILIAR', 'Auxiliar', 'Sus aulas: panel de marcado, corrección de asistencia y respuestas de mataderos.'))
       AS r (codigo, nombre, descripcion)
 WHERE EXISTS (SELECT 1 FROM usuario u WHERE u.rol = r.codigo);

INSERT INTO rol_permiso (rol_id, permiso)
SELECT r.id, p.permiso
  FROM (VALUES
        ('Director', 'AULAS_VER'), ('Director', 'TODAS_LAS_AULAS'), ('Director', 'ALUMNOS_VER'),
        ('Director', 'ASISTENCIA_VER'), ('Director', 'JUSTIFICACION_RESOLVER'), ('Director', 'MATADERO_VER'),
        ('Director', 'MATADERO_GESTIONAR'), ('Director', 'MATADERO_RESPUESTAS'), ('Director', 'PAGOS_VER'),
        ('Director', 'REPORTES'), ('Director', 'BITACORA'),
        ('Secretaría', 'AULAS_VER'), ('Secretaría', 'TODAS_LAS_AULAS'), ('Secretaría', 'HORARIOS_GESTIONAR'),
        ('Secretaría', 'ALUMNOS_VER'), ('Secretaría', 'ALUMNOS_GESTIONAR'), ('Secretaría', 'ALUMNOS_ELIMINAR'),
        ('Secretaría', 'ALUMNOS_ACCESO'), ('Secretaría', 'APODERADOS'), ('Secretaría', 'ASISTENCIA_VER'),
        ('Secretaría', 'JUSTIFICACION_CREAR'), ('Secretaría', 'PAGOS_VER'), ('Secretaría', 'PAGOS_GESTIONAR'),
        ('Secretaría', 'PAGOS_ANULAR'), ('Secretaría', 'PAGOS_CONFIGURAR'), ('Secretaría', 'REPORTES'),
        ('Auxiliar', 'AULAS_VER'), ('Auxiliar', 'ALUMNOS_VER'), ('Auxiliar', 'PANEL'), ('Auxiliar', 'ASISTENCIA_VER'),
        ('Auxiliar', 'ASISTENCIA_CORREGIR'), ('Auxiliar', 'JUSTIFICACION_CREAR'), ('Auxiliar', 'MATADERO_VER'),
        ('Auxiliar', 'MATADERO_RESPUESTAS'), ('Auxiliar', 'PAGOS_VER')) AS p (rol, permiso)
  JOIN rol r ON r.nombre = p.rol;

ALTER TABLE usuario ADD COLUMN rol_id UUID REFERENCES rol (id);
UPDATE usuario u SET rol_id = r.id
  FROM rol r
 WHERE r.nombre = CASE u.rol WHEN 'SUPERADMIN' THEN 'Superadministrador' WHEN 'DIRECTOR' THEN 'Director'
                             WHEN 'SECRETARIA' THEN 'Secretaría' WHEN 'AUXILIAR' THEN 'Auxiliar' END;
ALTER TABLE usuario DROP CONSTRAINT ck_usuario_rol;
ALTER TABLE usuario DROP COLUMN rol;

-- Permisos adicionales por persona: ahora puede ser cualquiera del catálogo.
DO $$
DECLARE c record;
BEGIN
    FOR c IN SELECT conname FROM pg_constraint
              WHERE conrelid = 'usuario_permiso'::regclass AND contype = 'c' LOOP
        EXECUTE format('ALTER TABLE usuario_permiso DROP CONSTRAINT %I', c.conname);
    END LOOP;
END $$;
-- «Gestionar pagos» incluía anular y configurar la mensualidad: quien lo tenía, lo conserva.
INSERT INTO usuario_permiso (usuario_id, permiso)
SELECT usuario_id, x.permiso FROM usuario_permiso
 CROSS JOIN (VALUES ('PAGOS_ANULAR'), ('PAGOS_CONFIGURAR')) AS x (permiso)
 WHERE usuario_permiso.permiso = 'PAGOS_GESTIONAR'
ON CONFLICT DO NOTHING;

-- Tipo de cuenta: PERSONAL entra al SIGA con un rol; ALUMNO entra solo a su portal, ligado a su ficha.
ALTER TABLE usuario ADD COLUMN tipo VARCHAR(10) NOT NULL DEFAULT 'PERSONAL';
ALTER TABLE usuario ADD COLUMN alumno_id UUID UNIQUE REFERENCES alumno (id) ON DELETE CASCADE;
ALTER TABLE usuario ADD CONSTRAINT ck_usuario_tipo CHECK (
       (tipo = 'PERSONAL' AND alumno_id IS NULL AND rol_id IS NOT NULL)
    OR (tipo = 'ALUMNO' AND alumno_id IS NOT NULL AND rol_id IS NULL));

-- Al borrar una cuenta (por ejemplo, al eliminar al alumno) se borran sus sesiones.
DO $$
DECLARE c record;
BEGIN
    FOR c IN SELECT conname FROM pg_constraint
              WHERE conrelid = 'sesion_renovacion'::regclass AND contype = 'f' LOOP
        EXECUTE format('ALTER TABLE sesion_renovacion DROP CONSTRAINT %I', c.conname);
    END LOOP;
END $$;
ALTER TABLE sesion_renovacion ADD CONSTRAINT sesion_renovacion_usuario_fk
    FOREIGN KEY (usuario_id) REFERENCES usuario (id) ON DELETE CASCADE;


-- ===== Aplicación de migración V14__calendario_clases.sql =====
-- Calendario académico con recurrencias, recuperaciones y días sin clase.
CREATE TABLE calendario_clase (
    id UUID PRIMARY KEY,
    aula_id UUID NOT NULL REFERENCES aula(id),
    curso VARCHAR(120) NOT NULL,
    dia_semana INT NOT NULL CHECK (dia_semana BETWEEN 1 AND 7),
    fecha_inicio DATE NOT NULL,
    fecha_fin DATE NOT NULL,
    hora_inicio TIME NOT NULL,
    hora_fin TIME NOT NULL,
    creado_en TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (fecha_fin >= fecha_inicio),
    CHECK (hora_fin > hora_inicio)
);
CREATE INDEX idx_calendario_clase_fecha ON calendario_clase(aula_id, fecha_inicio, fecha_fin, dia_semana);

CREATE TABLE calendario_recuperacion (
    id UUID PRIMARY KEY,
    aula_id UUID NOT NULL REFERENCES aula(id),
    fecha DATE NOT NULL,
    hora_inicio TIME NOT NULL,
    hora_fin TIME NOT NULL,
    creado_en TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (hora_fin > hora_inicio)
);
CREATE INDEX idx_calendario_recuperacion_fecha ON calendario_recuperacion(aula_id, fecha);

CREATE TABLE calendario_sin_clase (
    id UUID PRIMARY KEY,
    aula_id UUID NOT NULL REFERENCES aula(id),
    fecha DATE NOT NULL,
    motivo VARCHAR(160),
    creado_en TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE(aula_id, fecha)
);

-- Los horarios semanales anteriores pasan a ser recurrencias activas desde hoy.
INSERT INTO calendario_clase (id, aula_id, curso, dia_semana, fecha_inicio, fecha_fin, hora_inicio, hora_fin)
SELECT gen_random_uuid(), h.aula_id, h.curso, h.dia_semana, CURRENT_DATE, DATE '9999-12-31', h.hora_inicio, h.hora_fin
  FROM horario h;

CREATE OR REPLACE FUNCTION lista_cerrada(p_aula UUID, p_fecha DATE) RETURNS BOOLEAN
LANGUAGE sql STABLE AS $$
    SELECT NOT EXISTS (
        SELECT 1 FROM calendario_sin_clase d WHERE d.aula_id = p_aula AND d.fecha = p_fecha
    ) AND EXISTS (
        SELECT 1 FROM (
            SELECT h.hora_fin FROM calendario_clase h
             WHERE h.aula_id = p_aula AND h.dia_semana = CAST(EXTRACT(ISODOW FROM p_fecha) AS int)
               AND p_fecha BETWEEN h.fecha_inicio AND h.fecha_fin
            UNION ALL
            SELECT r.hora_fin FROM calendario_recuperacion r WHERE r.aula_id = p_aula AND r.fecha = p_fecha
        ) clases
        WHERE p_fecha < CAST(now() AT TIME ZONE 'America/Lima' AS date)
           OR (p_fecha = CAST(now() AT TIME ZONE 'America/Lima' AS date)
               AND NOT EXISTS (
                   SELECT 1 FROM (
                       SELECT h.hora_fin FROM calendario_clase h
                        WHERE h.aula_id = p_aula AND h.dia_semana = CAST(EXTRACT(ISODOW FROM p_fecha) AS int)
                          AND p_fecha BETWEEN h.fecha_inicio AND h.fecha_fin
                       UNION ALL
                       SELECT r.hora_fin FROM calendario_recuperacion r WHERE r.aula_id = p_aula AND r.fecha = p_fecha
                   ) futuras WHERE CAST(now() AT TIME ZONE 'America/Lima' AS time) < futuras.hora_fin
               ))
    )
$$;

CREATE OR REPLACE FUNCTION hay_clase(p_aula UUID, p_fecha DATE) RETURNS BOOLEAN
LANGUAGE sql STABLE AS $$
    SELECT NOT EXISTS (SELECT 1 FROM calendario_sin_clase d WHERE d.aula_id = p_aula AND d.fecha = p_fecha)
       AND (EXISTS (SELECT 1 FROM calendario_clase h WHERE h.aula_id = p_aula
                    AND h.dia_semana = CAST(EXTRACT(ISODOW FROM p_fecha) AS int)
                    AND p_fecha BETWEEN h.fecha_inicio AND h.fecha_fin)
            OR EXISTS (SELECT 1 FROM calendario_recuperacion r WHERE r.aula_id = p_aula AND r.fecha = p_fecha))
$$;


-- ===== Aplicación de migración V15__horarios_sin_cursos.sql =====
-- Los horarios solo indican si hay clases y en qué bloque horario.
-- Cualquier recurrencia abierta queda acotada al cierre configurado para este ciclo.
UPDATE calendario_clase
   SET fecha_fin = DATE '2026-12-31'
 WHERE fecha_fin > DATE '2026-12-31';

-- Al retirar los cursos, combinaciones que solo se distinguían por curso son un mismo bloque.
DELETE FROM calendario_clase a
 USING calendario_clase b
 WHERE a.id < b.id
   AND a.aula_id = b.aula_id
   AND a.dia_semana = b.dia_semana
   AND a.fecha_inicio = b.fecha_inicio
   AND a.fecha_fin = b.fecha_fin
   AND a.hora_inicio = b.hora_inicio
   AND a.hora_fin = b.hora_fin;

ALTER TABLE calendario_clase DROP COLUMN curso;

CREATE UNIQUE INDEX uq_calendario_clase_bloque
    ON calendario_clase(aula_id, dia_semana, fecha_inicio, fecha_fin, hora_inicio, hora_fin);


-- ===== Aplicación de migración V16__unificar_recuperaciones_en_clases.sql =====
-- Las recuperaciones existentes pasan a ser clases de una sola fecha.
INSERT INTO calendario_clase (id, aula_id, dia_semana, fecha_inicio, fecha_fin, hora_inicio, hora_fin)
SELECT gen_random_uuid(), r.aula_id, CAST(EXTRACT(ISODOW FROM r.fecha) AS int), r.fecha, r.fecha, r.hora_inicio, r.hora_fin
  FROM calendario_recuperacion r
ON CONFLICT (aula_id, dia_semana, fecha_inicio, fecha_fin, hora_inicio, hora_fin) DO NOTHING;

CREATE OR REPLACE FUNCTION lista_cerrada(p_aula UUID, p_fecha DATE) RETURNS BOOLEAN
LANGUAGE sql STABLE AS $$
    SELECT NOT EXISTS (
        SELECT 1 FROM calendario_sin_clase d WHERE d.aula_id = p_aula AND d.fecha = p_fecha
    ) AND EXISTS (
        SELECT 1 FROM calendario_clase h
         WHERE h.aula_id = p_aula
           AND h.dia_semana = CAST(EXTRACT(ISODOW FROM p_fecha) AS int)
           AND p_fecha BETWEEN h.fecha_inicio AND h.fecha_fin
           AND (p_fecha < CAST(now() AT TIME ZONE 'America/Lima' AS date)
                OR (p_fecha = CAST(now() AT TIME ZONE 'America/Lima' AS date)
                    AND NOT EXISTS (
                        SELECT 1 FROM calendario_clase futuras
                         WHERE futuras.aula_id = p_aula
                           AND futuras.dia_semana = CAST(EXTRACT(ISODOW FROM p_fecha) AS int)
                           AND p_fecha BETWEEN futuras.fecha_inicio AND futuras.fecha_fin
                           AND CAST(now() AT TIME ZONE 'America/Lima' AS time) < futuras.hora_fin
                    )))
    )
$$;

CREATE OR REPLACE FUNCTION hay_clase(p_aula UUID, p_fecha DATE) RETURNS BOOLEAN
LANGUAGE sql STABLE AS $$
    SELECT NOT EXISTS (SELECT 1 FROM calendario_sin_clase d WHERE d.aula_id = p_aula AND d.fecha = p_fecha)
       AND EXISTS (SELECT 1 FROM calendario_clase h WHERE h.aula_id = p_aula
                    AND h.dia_semana = CAST(EXTRACT(ISODOW FROM p_fecha) AS int)
                    AND p_fecha BETWEEN h.fecha_inicio AND h.fecha_fin)
$$;

DROP TABLE calendario_recuperacion;


-- La instalación aplica directamente el esquema actual (V1-V16), por eso Flyway inicia en versión 16.
CREATE TABLE flyway_schema_history (
    installed_rank INT PRIMARY KEY,
    version VARCHAR(50),
    description VARCHAR(200) NOT NULL,
    type VARCHAR(20) NOT NULL,
    script VARCHAR(1000) NOT NULL,
    checksum INT,
    installed_by VARCHAR(100) NOT NULL,
    installed_on TIMESTAMP NOT NULL DEFAULT now(),
    execution_time INT NOT NULL,
    success BOOLEAN NOT NULL
);
INSERT INTO flyway_schema_history
    (installed_rank, version, description, type, script, checksum, installed_by, execution_time, success)
VALUES (1, '16', '<< Flyway Baseline >>', 'BASELINE', '<< Flyway Baseline >>', NULL, current_user, 0, TRUE);

-- Datos de demostración totalmente ficticios. Se pueden borrar desde el módulo Sistema > Datos de prueba.
DO $demo$
DECLARE
    ciclo_id UUID := gen_random_uuid();
    aula_ids UUID[] := ARRAY[]::UUID[];
    alumno_ids UUID[] := ARRAY[]::UUID[];
    aula_id UUID;
    alumno_id UUID;
    familiar_id UUID;
    matadero_id UUID;
    cargo_id UUID;
    curso_ids UUID[];
    nombres TEXT[] := ARRAY['Ana Lucía','Bruno','Camila','Diego Alonso','Elena','Fabricio','Gabriela','Hugo','Iris','Joaquín','Karla','Leonel','Micaela','Nicolás','Olenka','Piero','Rosa María','Sebastián'];
    apellidos TEXT[] := ARRAY['Prueba','Ejemplo','Ficticio','Muestra','Ensayo','Modelo','Simulado','Inventado','Demostración'];
    carreras TEXT[] := ARRAY['Ingeniería de Sistemas e Informática','Medicina Humana','Derecho','Enfermería','Contabilidad'];
    condiciones TEXT[] := ARRAY['CPU','Pre','Colegiales'];
    cursos TEXT[] := ARRAY['Aritmética','Álgebra','Geometría','Trigonometría','Razonamiento Matemático'];
    respuestas TEXT[] := ARRAY['A','B','C','D','E'];
    i INT;
    j INT;
    q INT;
    m INT;
    dia INT;
    vence DATE;
    fecha_clase DATE;
    estado_marca TEXT;
    respuestas_alumno TEXT;
BEGIN
    INSERT INTO ciclo_academico (id, nombre, inicio, fin, activo, demo)
    VALUES (ciclo_id, 'Ciclo demostrativo', CURRENT_DATE - 60, CURRENT_DATE + 90, TRUE, TRUE);

    FOR j IN 1..3 LOOP
        aula_id := gen_random_uuid();
        aula_ids := array_append(aula_ids, aula_id);
        INSERT INTO aula (id, nombre, ciclo_id, hora_entrada, tolerancia_min, activa, demo)
        VALUES (aula_id,
            CASE j WHEN 1 THEN 'DEMO Mañana A - Centro' WHEN 2 THEN 'DEMO Mañana B - Centro' ELSE 'DEMO Tarde A - Norte' END,
            ciclo_id, CASE WHEN j = 3 THEN TIME '15:00' ELSE TIME '08:00' END, 10, TRUE, TRUE);
    END LOOP;

    FOR i IN 1..18 LOOP
        alumno_id := gen_random_uuid();
        aula_id := aula_ids[((i - 1) % 3) + 1];
        alumno_ids := array_append(alumno_ids, alumno_id);
        INSERT INTO alumno (id, dni, nombres, apellidos, carrera, condicion, aula_id, telefono, estado,
                            fecha_alta, activo_desde, mensualidad, dia_pago, cobro_desde, demo)
        VALUES (alumno_id, lpad((1000 + i)::TEXT, 8, '0'),
                nombres[((i - 1) % array_length(nombres, 1)) + 1],
                apellidos[((i - 1) % array_length(apellidos, 1)) + 1] || ' ' ||
                    apellidos[((i + 3) % array_length(apellidos, 1)) + 1],
                carreras[((i - 1) % array_length(carreras, 1)) + 1],
                condiciones[((i - 1) % array_length(condiciones, 1)) + 1],
                aula_id, '900' || lpad((100000 + i)::TEXT, 6, '0'), 'ACTIVA',
                date_trunc('month', CURRENT_DATE - INTERVAL '2 months')::DATE,
                date_trunc('month', CURRENT_DATE - INTERVAL '2 months')::DATE,
                250.00, 5, date_trunc('month', CURRENT_DATE - INTERVAL '2 months')::DATE, TRUE);
        INSERT INTO alumno_aula (alumno_id, aula_id, desde)
        VALUES (alumno_id, aula_id, date_trunc('month', CURRENT_DATE - INTERVAL '2 months')::DATE);

        IF i <= 9 THEN
            familiar_id := gen_random_uuid();
            INSERT INTO familiar (id, dni, nombres, apellidos, telefono, parentesco)
            VALUES (familiar_id, lpad((90000000 + i)::TEXT, 8, '0'),
                    CASE WHEN i % 2 = 0 THEN 'Patricia' ELSE 'Jorge' END,
                    apellidos[((i + 2) % array_length(apellidos, 1)) + 1] || ' ' ||
                        apellidos[((i + 5) % array_length(apellidos, 1)) + 1],
                    '910' || lpad((100000 + i)::TEXT, 6, '0'),
                    CASE WHEN i % 2 = 0 THEN 'Madre' ELSE 'Padre' END);
            INSERT INTO familiar_alumno (familiar_id, alumno_id) VALUES (familiar_id, alumno_id);
        END IF;
    END LOOP;

    FOR dia IN 1..10 LOOP
        fecha_clase := CURRENT_DATE - dia;
        IF EXTRACT(ISODOW FROM fecha_clase) BETWEEN 1 AND 6 THEN
            FOR i IN 1..18 LOOP
                IF (i + dia) % 9 <> 0 THEN
                    estado_marca := CASE WHEN (i + dia) % 5 = 0 THEN 'TARDANZA' ELSE 'ASISTIO' END;
                    INSERT INTO marca (id, alumno_id, aula_id, fecha, hora, estado, origen)
                    VALUES (gen_random_uuid(), alumno_ids[i], aula_ids[((i - 1) % 3) + 1],
                            fecha_clase,
                            (CASE WHEN ((i - 1) % 3) = 2 THEN TIME '15:00' ELSE TIME '08:00' END) +
                            CASE WHEN estado_marca = 'TARDANZA' THEN INTERVAL '17 minutes' ELSE INTERVAL '-5 minutes' END,
                            estado_marca, 'PANEL')
                    ON CONFLICT ON CONSTRAINT marca_alumno_id_fecha_key DO NOTHING;
                END IF;
            END LOOP;
        END IF;
    END LOOP;

    INSERT INTO justificacion (id, alumno_id, fecha, motivo, estado)
    VALUES (gen_random_uuid(), alumno_ids[4], CURRENT_DATE - 1, 'Cita médica (dato ficticio)', 'PENDIENTE')
    ON CONFLICT DO NOTHING;

    SELECT array_agg(id ORDER BY nombre) INTO curso_ids FROM curso WHERE nombre = ANY(cursos);
    FOR m IN 1..3 LOOP
        matadero_id := gen_random_uuid();
        INSERT INTO matadero (id, fecha, titulo, estado, demo)
        VALUES (matadero_id, CURRENT_DATE - (4 - m) * 3,
                'DEMO Práctica ' || m, CASE WHEN m = 3 THEN 'ABIERTO' ELSE 'CERRADO' END, TRUE);
        FOR q IN 1..5 LOOP
            INSERT INTO pregunta (matadero_id, numero, curso_id, enunciado, correcta, puntos, penalidad)
            VALUES (matadero_id, q, curso_ids[((q - 1) % array_length(curso_ids, 1)) + 1],
                    'Pregunta ficticia de ejemplo ' || q,
                    respuestas[q], 4.00, 0.00);
        END LOOP;
        FOR i IN 1..(CASE WHEN m = 3 THEN 10 ELSE 18 END) LOOP
            respuestas_alumno := '';
            FOR q IN 1..5 LOOP
                respuestas_alumno := respuestas_alumno ||
                    CASE WHEN (i + q + m) % 4 = 0 THEN
                        CASE respuestas[q] WHEN 'A' THEN 'B' ELSE 'A' END
                    ELSE respuestas[q] END;
            END LOOP;
            INSERT INTO hoja_respuesta (matadero_id, alumno_id, respuestas)
            VALUES (matadero_id, alumno_ids[i], respuestas_alumno);
        END LOOP;
    END LOOP;

    FOR m IN 0..2 LOOP
        FOR i IN 1..18 LOOP
            vence := (date_trunc('month', CURRENT_DATE)::DATE - make_interval(months => m))::DATE + 4;
            cargo_id := gen_random_uuid();
            INSERT INTO cargo (id, alumno_id, periodo, concepto, vence, monto)
            VALUES (cargo_id, alumno_ids[i], to_char(vence, 'YYYY-MM'), 'Mensualidad DEMO', vence, 250.00);
            IF i % 4 = 0 THEN
                INSERT INTO pago (id, cargo_id, fecha, monto, medio, referencia)
                VALUES (gen_random_uuid(), cargo_id, LEAST(vence, CURRENT_DATE), 250.00, 'Efectivo', 'DEMO');
            ELSIF i % 4 = 1 THEN
                INSERT INTO pago (id, cargo_id, fecha, monto, medio, referencia)
                VALUES (gen_random_uuid(), cargo_id, LEAST(vence, CURRENT_DATE), 100.00, 'Yape', 'DEMO');
            END IF;
        END LOOP;
    END LOOP;

END
$demo$;
