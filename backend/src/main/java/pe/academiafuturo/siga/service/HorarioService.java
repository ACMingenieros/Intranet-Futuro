package pe.academiafuturo.siga.service;

import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.academiafuturo.siga.common.*;

/** Horarios por aula: qué curso se dicta, qué día y en qué franja. Son la base de la lista diaria. */
@Service
public class HorarioService {
    private final Db db;
    private final Auditoria bitacora;

    public HorarioService(Db db, Auditoria bitacora) {
        this.db = db;
        this.bitacora = bitacora;
    }

    public record Datos(UUID aulaId, Integer diaSemana, String horaInicio, String horaFin, String curso) {
    }

    private record Valor(UUID aula, int dia, LocalTime inicio, LocalTime fin, String curso) {
    }

    public List<Map<String, Object>> listar(UUID aulaId) {
        return db.list("""
                SELECT h.id, h.aula_id AS "aulaId", a.nombre AS aula, h.dia_semana AS "diaSemana",
                       h.hora_inicio AS "horaInicio", h.hora_fin AS "horaFin", h.curso
                  FROM horario h JOIN aula a ON a.id = h.aula_id
                 WHERE CAST(:aula AS uuid) IS NULL OR h.aula_id = CAST(:aula AS uuid)
                 ORDER BY a.nombre, h.dia_semana, h.hora_inicio
                """, Db.p("aula", aulaId));
    }

    @Transactional
    public UUID crear(Datos d) {
        Valor v = validar(d, null);
        UUID id = UUID.randomUUID();
        db.run("""
                INSERT INTO horario (id, aula_id, dia_semana, hora_inicio, hora_fin, curso)
                VALUES (:id, :aula, :dia, :inicio, :fin, :curso)
                """, parametros(id, v));
        bitacora.registrar("CREAR", "horario", id, "Horario de " + v.curso() + " (" + nombreAula(v.aula()) + ")");
        return id;
    }

    @Transactional
    public void editar(UUID id, Datos d) {
        db.require("SELECT id FROM horario WHERE id = :id", Db.p("id", id), "Horario no encontrado");
        Valor v = validar(d, id);
        db.run("""
                UPDATE horario SET aula_id = :aula, dia_semana = :dia, hora_inicio = :inicio, hora_fin = :fin, curso = :curso
                 WHERE id = :id
                """, parametros(id, v));
        bitacora.registrar("EDITAR", "horario", id, "Editó el horario de " + v.curso() + " (" + nombreAula(v.aula()) + ")");
    }

    @Transactional
    public void eliminar(UUID id) {
        Map<String, Object> h = db.require("SELECT curso FROM horario WHERE id = :id", Db.p("id", id), "Horario no encontrado");
        db.run("DELETE FROM horario WHERE id = :id", Db.p("id", id));
        bitacora.registrar("ELIMINAR", "horario", id, "Eliminó el horario de " + h.get("curso"));
    }

    private Valor validar(Datos d, UUID id) {
        if (d == null || d.aulaId() == null) throw ApiException.bad("Elige el aula");
        if (d.diaSemana() == null || d.diaSemana() < 1 || d.diaSemana() > 7)
            throw ApiException.bad("El día de la semana no es válido");
        LocalTime inicio = hora(d.horaInicio(), "Indica la hora de inicio");
        LocalTime fin = hora(d.horaFin(), "Indica la hora de fin");
        if (!fin.isAfter(inicio)) throw ApiException.bad("La hora de fin debe ser posterior a la de inicio");
        String curso = AulaService.texto(d.curso(), 120, "Escribe el curso");
        db.require("SELECT id FROM aula WHERE id = :id", Db.p("id", d.aulaId()), "Aula no encontrada");
        long choques = db.count("""
                SELECT count(*) FROM horario
                 WHERE aula_id = :aula AND dia_semana = :dia AND hora_inicio < :fin AND hora_fin > :inicio
                   AND (CAST(:id AS uuid) IS NULL OR id <> CAST(:id AS uuid))
                """, Db.p("aula", d.aulaId(), "dia", d.diaSemana(), "inicio", inicio, "fin", fin, "id", id));
        if (choques > 0) throw ApiException.conflict("Ese horario choca con otro del mismo aula y día");
        return new Valor(d.aulaId(), d.diaSemana(), inicio, fin, curso);
    }

    private static LocalTime hora(String value, String faltante) {
        if (value == null || value.isBlank()) throw ApiException.bad(faltante);
        try {
            return LocalTime.parse(value.trim());
        } catch (DateTimeParseException e) {
            throw ApiException.bad("La hora debe tener formato HH:mm");
        }
    }

    private static Map<String, Object> parametros(UUID id, Valor v) {
        return Db.p("id", id, "aula", v.aula(), "dia", v.dia(), "inicio", v.inicio(), "fin", v.fin(), "curso", v.curso());
    }

    private String nombreAula(UUID aula) {
        return db.one("SELECT nombre FROM aula WHERE id = :id", Db.p("id", aula))
                .map(r -> (String) r.get("nombre")).orElse("aula");
    }
}
