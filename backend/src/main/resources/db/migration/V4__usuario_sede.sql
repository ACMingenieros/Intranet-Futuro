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
