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
