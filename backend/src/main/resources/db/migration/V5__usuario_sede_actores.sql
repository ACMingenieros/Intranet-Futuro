ALTER TABLE usuario_sede
    ADD COLUMN asignado_por UUID REFERENCES usuario(id),
    ADD COLUMN revocado_por UUID REFERENCES usuario(id);
