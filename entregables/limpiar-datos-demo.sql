-- Elimina los registros ficticios marcados por la aplicación como demo.
-- Ejecutar contra la base que se desea limpiar:
--   psql -U <usuario_app> -d <nombre_base> -v ON_ERROR_STOP=1 -f limpiar-datos-demo.sql
-- Conserva el esquema, cursos, configuración, usuarios y datos que no estén marcados como demo.
-- Las entradas de bitácora se conservan porque la bitácora es inmutable y está encadenada por hash.

BEGIN;

-- Guardar los apoderados vinculados a alumnos demo antes de que se borren las relaciones.
CREATE TEMP TABLE demo_familiares_limpieza ON COMMIT DROP AS
SELECT DISTINCT fa.familiar_id
  FROM familiar_alumno fa
  JOIN alumno a ON a.id = fa.alumno_id
 WHERE a.demo;

-- Eliminar los mataderos de demostración; sus preguntas, hojas y asignaciones tienen cascada.
DELETE FROM matadero WHERE demo;

-- Quitar relaciones explícitamente y borrar estudiantes demo. Cargos, pagos, asistencia,
-- justificaciones y accesos de esos alumnos se eliminan por sus claves con ON DELETE CASCADE.
DELETE FROM familiar_alumno fa
 USING alumno a
 WHERE fa.alumno_id = a.id AND a.demo;

DELETE FROM alumno WHERE demo;

-- Borrar apoderados demo que quedaron sin vínculos. Si también están asociados a un alumno real,
-- se conservan junto con esa relación.
DELETE FROM familiar f
 USING demo_familiares_limpieza d
 WHERE f.id = d.familiar_id
   AND NOT EXISTS (SELECT 1 FROM familiar_alumno fa WHERE fa.familiar_id = f.id);

-- Solo retirar aulas demo que no se hayan reutilizado con alumnos, registros o mataderos reales.
CREATE TEMP TABLE demo_aulas_limpieza ON COMMIT DROP AS
SELECT a.id
  FROM aula a
 WHERE a.demo
   AND NOT EXISTS (SELECT 1 FROM alumno s WHERE s.aula_id = a.id)
   AND NOT EXISTS (SELECT 1 FROM alumno_aula aa WHERE aa.aula_id = a.id)
   AND NOT EXISTS (SELECT 1 FROM marca m WHERE m.aula_id = a.id)
   AND NOT EXISTS (SELECT 1 FROM matadero_aula ma WHERE ma.aula_id = a.id);

DELETE FROM calendario_sin_clase WHERE aula_id IN (SELECT id FROM demo_aulas_limpieza);
DELETE FROM calendario_clase WHERE aula_id IN (SELECT id FROM demo_aulas_limpieza);
DELETE FROM aula WHERE id IN (SELECT id FROM demo_aulas_limpieza);

-- Lo que se reutilizó se conserva y deja de estar marcado como demo.
UPDATE aula SET demo = FALSE WHERE demo;
DELETE FROM ciclo_academico c
 WHERE c.demo AND NOT EXISTS (SELECT 1 FROM aula a WHERE a.ciclo_id = c.id);
UPDATE ciclo_academico SET demo = FALSE WHERE demo;

COMMIT;

-- Resumen: estas cantidades deben ser cero salvo aulas/ciclos demo reutilizados,
-- que se conservan deliberadamente con demo = FALSE.
SELECT
    (SELECT count(*) FROM alumno WHERE demo) AS alumnos_demo_restantes,
    (SELECT count(*) FROM matadero WHERE demo) AS mataderos_demo_restantes,
    (SELECT count(*) FROM aula WHERE demo) AS aulas_demo_restantes,
    (SELECT count(*) FROM ciclo_academico WHERE demo) AS ciclos_demo_restantes;
