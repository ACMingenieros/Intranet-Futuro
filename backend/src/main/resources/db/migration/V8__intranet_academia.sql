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
