-- Documento: el tipo ya no se deduce del formato; lo elige quien registra (por defecto DNI).
-- ck_alumno_documento (V10) sigue exigiendo que el número cuadre con el tipo.
DROP TRIGGER alumno_documento_tipo ON alumno;
DROP FUNCTION alumno_documento_tipo();

-- Esquema anterior a la intranet (V1-V7) que el sistema ya no usa: se elimina.
ALTER TABLE usuario DROP COLUMN persona_id;
DROP TABLE clase_matricula, asistencia, credencial_qr, matricula, clase, grupo, periodo_academico,
           estudiante_apoderado, apoderado, estudiante, usuario_sede, sede, persona, ciclo;
