CREATE TABLE sesion_renovacion (
    id UUID PRIMARY KEY,
    usuario_id UUID NOT NULL REFERENCES usuario(id),
    token_hash CHAR(64) NOT NULL UNIQUE,
    vence_en TIMESTAMPTZ NOT NULL,
    revocado_en TIMESTAMPTZ
);

CREATE INDEX idx_sesion_renovacion_usuario ON sesion_renovacion(usuario_id);