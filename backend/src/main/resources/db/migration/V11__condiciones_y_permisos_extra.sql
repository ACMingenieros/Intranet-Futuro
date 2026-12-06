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
