-- Las recuperaciones existentes pasan a ser clases de una sola fecha.
INSERT INTO calendario_clase (id, aula_id, dia_semana, fecha_inicio, fecha_fin, hora_inicio, hora_fin)
SELECT gen_random_uuid(), r.aula_id, CAST(EXTRACT(ISODOW FROM r.fecha) AS int), r.fecha, r.fecha, r.hora_inicio, r.hora_fin
  FROM calendario_recuperacion r
ON CONFLICT (aula_id, dia_semana, fecha_inicio, fecha_fin, hora_inicio, hora_fin) DO NOTHING;

CREATE OR REPLACE FUNCTION lista_cerrada(p_aula UUID, p_fecha DATE) RETURNS BOOLEAN
LANGUAGE sql STABLE AS $$
    SELECT NOT EXISTS (
        SELECT 1 FROM calendario_sin_clase d WHERE d.aula_id = p_aula AND d.fecha = p_fecha
    ) AND EXISTS (
        SELECT 1 FROM calendario_clase h
         WHERE h.aula_id = p_aula
           AND h.dia_semana = CAST(EXTRACT(ISODOW FROM p_fecha) AS int)
           AND p_fecha BETWEEN h.fecha_inicio AND h.fecha_fin
           AND (p_fecha < CAST(now() AT TIME ZONE 'America/Lima' AS date)
                OR (p_fecha = CAST(now() AT TIME ZONE 'America/Lima' AS date)
                    AND NOT EXISTS (
                        SELECT 1 FROM calendario_clase futuras
                         WHERE futuras.aula_id = p_aula
                           AND futuras.dia_semana = CAST(EXTRACT(ISODOW FROM p_fecha) AS int)
                           AND p_fecha BETWEEN futuras.fecha_inicio AND futuras.fecha_fin
                           AND CAST(now() AT TIME ZONE 'America/Lima' AS time) < futuras.hora_fin
                    )))
    )
$$;

CREATE OR REPLACE FUNCTION hay_clase(p_aula UUID, p_fecha DATE) RETURNS BOOLEAN
LANGUAGE sql STABLE AS $$
    SELECT NOT EXISTS (SELECT 1 FROM calendario_sin_clase d WHERE d.aula_id = p_aula AND d.fecha = p_fecha)
       AND EXISTS (SELECT 1 FROM calendario_clase h WHERE h.aula_id = p_aula
                    AND h.dia_semana = CAST(EXTRACT(ISODOW FROM p_fecha) AS int)
                    AND p_fecha BETWEEN h.fecha_inicio AND h.fecha_fin)
$$;

DROP TABLE calendario_recuperacion;
