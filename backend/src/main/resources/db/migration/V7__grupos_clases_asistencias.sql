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
