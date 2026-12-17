package pe.academiafuturo.siga.service;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.academiafuturo.siga.common.*;
import pe.academiafuturo.siga.security.Actual;
import pe.academiafuturo.siga.security.UsuarioActual;

/** Calendario de clases recurrentes y días sin clase. */
@Service
public class HorarioService {
    private final Db db;
    private final Auditoria bitacora;

    public HorarioService(Db db, Auditoria bitacora) { this.db = db; this.bitacora = bitacora; }

    public record Clase(LocalDate desde, LocalDate hasta, List<Integer> dias, List<UUID> aulas,
                        LocalTime horaInicio, LocalTime horaFin) {}
    public record SinClase(LocalDate fecha, List<UUID> aulas, String motivo, Boolean confirmarRegistros) {}
    public record ResultadoSinClase(boolean requiereConfirmacion, long asistencias) {}

    private List<UUID> aulasVisibles(List<UUID> seleccionadas) {
        UsuarioActual user = Actual.usuario();
        if (seleccionadas == null || seleccionadas.isEmpty()) throw ApiException.bad("Selecciona al menos un aula");
        for (UUID aula : seleccionadas) if (!user.veAula(aula)) throw ApiException.forbidden("No tienes acceso a una de las aulas seleccionadas");
        return seleccionadas.stream().distinct().toList();
    }

    public List<Map<String, Object>> calendario(LocalDate desde, LocalDate hasta, UUID aulaId) {
        UsuarioActual user = Actual.usuario();
        if (aulaId != null && !user.veAula(aulaId)) throw ApiException.forbidden("Esa aula no está asignada a tu usuario");
        LocalDate to = hasta == null ? LocalDate.now() : hasta;
        LocalDate from = desde == null ? to.withDayOfMonth(1) : desde;
        if (from.isAfter(to)) throw ApiException.bad("La fecha inicial es posterior a la final");
        if (ChronoUnit.DAYS.between(from, to) > 400) throw ApiException.bad("El rango máximo es de 400 días");
        return db.list("""
                WITH aulas AS (
                    SELECT id, nombre FROM aula WHERE (:todas OR id IN (:aulas)) AND (CAST(:aula AS uuid) IS NULL OR id = CAST(:aula AS uuid))
                ), fechas AS (
                    SELECT a.id AS aula_id, a.nombre AS aula, CAST(d AS date) AS fecha
                      FROM aulas a CROSS JOIN generate_series(CAST(:desde AS date), CAST(:hasta AS date), interval '1 day') d
                ), programadas AS (
                    SELECT f.aula_id, f.aula, f.fecha,
                           EXISTS (SELECT 1 FROM calendario_clase h WHERE h.aula_id = f.aula_id
                             AND h.dia_semana = CAST(EXTRACT(ISODOW FROM f.fecha) AS int)
                             AND f.fecha BETWEEN h.fecha_inicio AND h.fecha_fin) AS hay_clase,
                           EXISTS (SELECT 1 FROM calendario_sin_clase s WHERE s.aula_id = f.aula_id AND s.fecha = f.fecha) AS suspendida,
                           (SELECT string_agg(DISTINCT x.detalle, ', ' ORDER BY x.detalle) FROM (
                              SELECT to_char(h.hora_inicio, 'HH24:MI') || '–' || to_char(h.hora_fin, 'HH24:MI') AS detalle FROM calendario_clase h WHERE h.aula_id = f.aula_id
                                AND h.dia_semana = CAST(EXTRACT(ISODOW FROM f.fecha) AS int) AND f.fecha BETWEEN h.fecha_inicio AND h.fecha_fin
                           ) x) AS detalles
                      FROM fechas f
                )
                SELECT aula_id AS "aulaId", aula, fecha, CASE WHEN suspendida THEN FALSE ELSE hay_clase END AS "hayClase",
                       CASE WHEN suspendida THEN 'Sin clases' WHEN hay_clase THEN coalesce(detalles, 'Clase') ELSE NULL END AS detalle,
                       suspendida AS "sinClases"
                  FROM programadas ORDER BY fecha, aula
                """, Db.p("desde", from, "hasta", to, "aula", aulaId,
                "todas", user.todasLasAulas(), "aulas", Db.ids(user.aulas())));
    }

    public List<Map<String, Object>> aulas() {
        UsuarioActual user = Actual.usuario();
        return db.list("SELECT id, nombre FROM aula WHERE activa AND (:todas OR id IN (:aulas)) ORDER BY nombre",
                Db.p("todas", user.todasLasAulas(), "aulas", Db.ids(user.aulas())));
    }

    @Transactional
    public void crearClase(Clase d) {
        if (d == null || d.desde() == null || d.hasta() == null || d.desde().isAfter(d.hasta())) throw ApiException.bad("Indica un rango de fechas válido");
        if (ChronoUnit.DAYS.between(d.desde(), d.hasta()) > 400) throw ApiException.bad("El periodo máximo es de 400 días");
        if (d.dias() == null || d.dias().isEmpty() || d.dias().stream().anyMatch(day -> day < 1 || day > 7)) throw ApiException.bad("Selecciona los días de clase");
        validarHoras(d.horaInicio(), d.horaFin());
        List<UUID> aulas = aulasVisibles(d.aulas());
        for (UUID aula : aulas) for (int dia : d.dias().stream().distinct().toList()) {
            db.run("INSERT INTO calendario_clase(id,aula_id,dia_semana,fecha_inicio,fecha_fin,hora_inicio,hora_fin) VALUES(:id,:aula,:dia,:desde,:hasta,:inicio,:fin)",
                Db.p("id", UUID.randomUUID(), "aula", aula, "dia", dia, "desde", d.desde(), "hasta", d.hasta(), "inicio", d.horaInicio(), "fin", d.horaFin()));
        }
        bitacora.registrar("CREAR", "horario", UUID.randomUUID(), "Programó clases recurrentes del " + d.desde() + " al " + d.hasta());
    }

    @Transactional
    public ResultadoSinClase crearSinClase(SinClase d) {
        if (d == null || d.fecha() == null) throw ApiException.bad("Selecciona la fecha sin clases");
        String motivo = d.motivo() == null || d.motivo().isBlank() ? null : AulaService.texto(d.motivo(), 160, "Motivo no válido");
        List<UUID> aulas = aulasVisibles(d.aulas());
        long marcas = db.count("SELECT count(*) FROM marca WHERE fecha=:fecha AND aula_id IN (:aulas)", Db.p("fecha", d.fecha(), "aulas", Db.ids(aulas)));
        if (marcas > 0 && !Boolean.TRUE.equals(d.confirmarRegistros())) return new ResultadoSinClase(true, marcas);
        for (UUID aula : aulas) db.run("INSERT INTO calendario_sin_clase(id,aula_id,fecha,motivo) VALUES(:id,:aula,:fecha,:motivo) ON CONFLICT(aula_id,fecha) DO UPDATE SET motivo=excluded.motivo", Db.p("id", UUID.randomUUID(), "aula", aula, "fecha", d.fecha(), "motivo", motivo));
        bitacora.registrar("CREAR", "sin_clases", UUID.randomUUID(), "Marcó día sin clases " + d.fecha());
        return new ResultadoSinClase(false, marcas);
    }

    @Transactional
    public void eliminarSinClase(UUID aula, LocalDate fecha) {
        aulasVisibles(List.of(aula));
        db.run("DELETE FROM calendario_sin_clase WHERE aula_id=:aula AND fecha=:fecha", Db.p("aula", aula, "fecha", fecha));
    }

    private static void validarHoras(LocalTime inicio, LocalTime fin) {
        if (inicio == null || fin == null || !fin.isAfter(inicio)) throw ApiException.bad("Indica horas válidas de inicio y fin");
    }
}
