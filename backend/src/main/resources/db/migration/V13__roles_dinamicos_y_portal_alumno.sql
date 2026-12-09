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
