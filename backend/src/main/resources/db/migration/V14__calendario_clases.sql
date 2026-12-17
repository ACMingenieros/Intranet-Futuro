-- Calendario académico con recurrencias, recuperaciones y días sin clase.
CREATE TABLE calendario_clase (
    id UUID PRIMARY KEY,
    aula_id UUID NOT NULL REFERENCES aula(id),
    curso VARCHAR(120) NOT NULL,
    dia_semana INT NOT NULL CHECK (dia_semana BETWEEN 1 AND 7),
    fecha_inicio DATE NOT NULL,
    fecha_fin DATE NOT NULL,
    hora_inicio TIME NOT NULL,
    hora_fin TIME NOT NULL,
    creado_en TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (fecha_fin >= fecha_inicio),
    CHECK (hora_fin > hora_inicio)
);
CREATE INDEX idx_calendario_clase_fecha ON calendario_clase(aula_id, fecha_inicio, fecha_fin, dia_semana);

CREATE TABLE calendario_recuperacion (
    id UUID PRIMARY KEY,
    aula_id UUID NOT NULL REFERENCES aula(id),
    fecha DATE NOT NULL,
    hora_inicio TIME NOT NULL,
    hora_fin TIME NOT NULL,
    creado_en TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (hora_fin > hora_inicio)
);
CREATE INDEX idx_calendario_recuperacion_fecha ON calendario_recuperacion(aula_id, fecha);

CREATE TABLE calendario_sin_clase (
    id UUID PRIMARY KEY,
    aula_id UUID NOT NULL REFERENCES aula(id),
    fecha DATE NOT NULL,
    motivo VARCHAR(160),
    creado_en TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE(aula_id, fecha)
);

-- Los horarios semanales anteriores pasan a ser recurrencias activas desde hoy.
INSERT INTO calendario_clase (id, aula_id, curso, dia_semana, fecha_inicio, fecha_fin, hora_inicio, hora_fin)
SELECT gen_random_uuid(), h.aula_id, h.curso, h.dia_semana, CURRENT_DATE, DATE '9999-12-31', h.hora_inicio, h.hora_fin
  FROM horario h;

CREATE OR REPLACE FUNCTION lista_cerrada(p_aula UUID, p_fecha DATE) RETURNS BOOLEAN
LANGUAGE sql STABLE AS $$
    SELECT NOT EXISTS (
        SELECT 1 FROM calendario_sin_clase d WHERE d.aula_id = p_aula AND d.fecha = p_fecha
    ) AND EXISTS (
        SELECT 1 FROM (
            SELECT h.hora_fin FROM calendario_clase h
             WHERE h.aula_id = p_aula AND h.dia_semana = CAST(EXTRACT(ISODOW FROM p_fecha) AS int)
               AND p_fecha BETWEEN h.fecha_inicio AND h.fecha_fin
            UNION ALL
            SELECT r.hora_fin FROM calendario_recuperacion r WHERE r.aula_id = p_aula AND r.fecha = p_fecha
        ) clases
        WHERE p_fecha < CAST(now() AT TIME ZONE 'America/Lima' AS date)
           OR (p_fecha = CAST(now() AT TIME ZONE 'America/Lima' AS date)
               AND NOT EXISTS (
                   SELECT 1 FROM (
                       SELECT h.hora_fin FROM calendario_clase h
                        WHERE h.aula_id = p_aula AND h.dia_semana = CAST(EXTRACT(ISODOW FROM p_fecha) AS int)
                          AND p_fecha BETWEEN h.fecha_inicio AND h.fecha_fin
                       UNION ALL
                       SELECT r.hora_fin FROM calendario_recuperacion r WHERE r.aula_id = p_aula AND r.fecha = p_fecha
                   ) futuras WHERE CAST(now() AT TIME ZONE 'America/Lima' AS time) < futuras.hora_fin
               ))
    )
$$;

CREATE OR REPLACE FUNCTION hay_clase(p_aula UUID, p_fecha DATE) RETURNS BOOLEAN
LANGUAGE sql STABLE AS $$
    SELECT NOT EXISTS (SELECT 1 FROM calendario_sin_clase d WHERE d.aula_id = p_aula AND d.fecha = p_fecha)
       AND (EXISTS (SELECT 1 FROM calendario_clase h WHERE h.aula_id = p_aula
                    AND h.dia_semana = CAST(EXTRACT(ISODOW FROM p_fecha) AS int)
                    AND p_fecha BETWEEN h.fecha_inicio AND h.fecha_fin)
            OR EXISTS (SELECT 1 FROM calendario_recuperacion r WHERE r.aula_id = p_aula AND r.fecha = p_fecha))
$$;
