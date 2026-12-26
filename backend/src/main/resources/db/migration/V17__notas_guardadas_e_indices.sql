-- V17: la nota se guarda junto a la hoja de respuestas (antes se recalculaba para toda la academia en cada
-- consulta del portal), índices para el registro de actividad y espacio para nombres de rol largos.

-- Única fórmula de la nota: correctas suman, erradas restan la penalidad, en blanco vale 0.
CREATE FUNCTION nota_de(p_matadero UUID, p_respuestas VARCHAR) RETURNS NUMERIC
LANGUAGE sql STABLE AS $$
    SELECT sum(CASE WHEN substr(p_respuestas, q.numero, 1) = q.correcta THEN q.puntos
                    WHEN substr(p_respuestas, q.numero, 1) IN ('', '-') THEN 0
                    ELSE -q.penalidad END)
      FROM pregunta q WHERE q.matadero_id = p_matadero
$$;

ALTER TABLE hoja_respuesta ADD COLUMN nota NUMERIC;
UPDATE hoja_respuesta h SET nota = v.nota
  FROM v_nota v WHERE v.matadero_id = h.matadero_id AND v.alumno_id = h.alumno_id;

-- La base mantiene la nota al día: nadie tiene que acordarse de recalcularla.
CREATE FUNCTION hoja_respuesta_nota() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    NEW.nota := nota_de(NEW.matadero_id, NEW.respuestas);
    RETURN NEW;
END $$;
CREATE TRIGGER hoja_respuesta_nota BEFORE INSERT OR UPDATE ON hoja_respuesta
    FOR EACH ROW EXECUTE FUNCTION hoja_respuesta_nota();

-- Al cambiar la clave, los puntos o la penalidad se recalculan las hojas de ese matadero.
CREATE FUNCTION pregunta_recalcular() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    UPDATE hoja_respuesta SET nota = NULL WHERE matadero_id IN (SELECT DISTINCT matadero_id FROM cambiadas);
    RETURN NULL;
END $$;
CREATE TRIGGER pregunta_nueva AFTER INSERT ON pregunta
    REFERENCING NEW TABLE AS cambiadas FOR EACH STATEMENT EXECUTE FUNCTION pregunta_recalcular();
CREATE TRIGGER pregunta_editada AFTER UPDATE ON pregunta
    REFERENCING NEW TABLE AS cambiadas FOR EACH STATEMENT EXECUTE FUNCTION pregunta_recalcular();
CREATE TRIGGER pregunta_borrada AFTER DELETE ON pregunta
    REFERENCING OLD TABLE AS cambiadas FOR EACH STATEMENT EXECUTE FUNCTION pregunta_recalcular();

CREATE OR REPLACE VIEW v_nota AS
SELECT matadero_id, alumno_id, nota FROM hoja_respuesta WHERE nota IS NOT NULL;

CREATE INDEX idx_hoja_alumno ON hoja_respuesta (alumno_id);

-- El nombre de un rol admite 60 caracteres, pero aquí solo cabían 30: con un rol largo el ingreso fallaba.
ALTER TABLE bitacora ALTER COLUMN rol TYPE VARCHAR(60);

-- «Último ingreso» en Usuarios y en la ficha del estudiante.
CREATE INDEX idx_bitacora_ingresos ON bitacora (usuario_id, fecha) WHERE accion = 'LOGIN';

-- El número de fila se pedía antes de esperar el turno: con dos anotaciones a la vez, la que enlazaba segunda podía
-- quedar con número menor, y la verificación avisaba una alteración que no existió. Ahora se toma ya en el turno.
CREATE OR REPLACE FUNCTION bitacora_encadenar() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE previo VARCHAR(64);
BEGIN
    -- Un solo insertador a la vez: así cada fila enlaza con la última confirmada.
    PERFORM pg_advisory_xact_lock(7001);
    NEW.id := nextval(pg_get_serial_sequence('bitacora', 'id'));
    SELECT hash INTO previo FROM bitacora ORDER BY id DESC LIMIT 1;
    NEW.hash_previo := previo;
    NEW.hash := bitacora_calcular(previo, NEW);
    RETURN NEW;
END $$;
