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
