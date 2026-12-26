package pe.academiafuturo.siga.service;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.academiafuturo.siga.common.*;
import pe.academiafuturo.siga.security.Actual;
import pe.academiafuturo.siga.security.UsuarioActual;

/** Calendario de clases recurrentes y días sin clase. */
@Service
public class HorarioService {
    private static final String[] DIAS = {"lunes", "martes", "miércoles", "jueves", "viernes", "sábados", "domingos"};
    private static final DateTimeFormatter DMY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private final Db db;
    private final Auditoria bitacora;
    private final Reloj reloj;

    public HorarioService(Db db, Auditoria bitacora, Reloj reloj) { this.db = db; this.bitacora = bitacora; this.reloj = reloj; }

    public record Clase(LocalDate desde, LocalDate hasta, List<Integer> dias, List<UUID> aulas,
                        LocalTime horaInicio, LocalTime horaFin) {}
    public record SinClase(LocalDate fecha, List<UUID> aulas, String motivo, Boolean confirmarRegistros) {}
    public record ResultadoSinClase(boolean requiereConfirmacion, long asistencias) {}
    public record CambiarFin(List<UUID> ids, LocalDate hasta) {}
    public record Seleccion(List<UUID> ids) {}
    public record ResultadoEliminar(int eliminadas, int recortadas) {}

    private List<UUID> aulasVisibles(List<UUID> seleccionadas) {
        UsuarioActual user = Actual.usuario();
        if (seleccionadas == null || seleccionadas.isEmpty()) throw ApiException.bad("Selecciona al menos un aula");
        for (UUID aula : seleccionadas) if (!user.veAula(aula)) throw ApiException.forbidden("No tienes acceso a una de las aulas seleccionadas");
        return seleccionadas.stream().distinct().toList();
    }

    public List<Map<String, Object>> calendario(LocalDate desde, LocalDate hasta, UUID aulaId) {
        UsuarioActual user = Actual.usuario();
        if (aulaId != null && !user.veAula(aulaId)) throw ApiException.forbidden("Esa aula no está asignada a tu usuario");
        LocalDate to = hasta == null ? reloj.hoy() : hasta;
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
        reloj.razonable(d.desde(), "La fecha de inicio no es válida");
        reloj.razonable(d.hasta(), "La fecha final no es válida");
        if (ChronoUnit.DAYS.between(d.desde(), d.hasta()) > 400) throw ApiException.bad("El periodo máximo es de 400 días");
        if (d.dias() == null || d.dias().isEmpty() || d.dias().stream().anyMatch(day -> day < 1 || day > 7)) throw ApiException.bad("Selecciona los días de clase");
        validarHoras(d.horaInicio(), d.horaFin());
        List<UUID> aulas = aulasVisibles(d.aulas());
        List<Integer> dias = d.dias().stream().distinct().toList();
        for (UUID aula : aulas) verificarCruces(aula, dias, d.desde(), d.hasta(), d.horaInicio(), d.horaFin(), List.of());
        for (UUID aula : aulas) for (int dia : dias) {
            db.run("INSERT INTO calendario_clase(id,aula_id,dia_semana,fecha_inicio,fecha_fin,hora_inicio,hora_fin) VALUES(:id,:aula,:dia,:desde,:hasta,:inicio,:fin)",
                Db.p("id", UUID.randomUUID(), "aula", aula, "dia", dia, "desde", d.desde(), "hasta", d.hasta(), "inicio", d.horaInicio(), "fin", d.horaFin()));
        }
        bitacora.registrar("CREAR", "horario", UUID.randomUUID(), "Programó clases del " + DMY.format(d.desde()) + " al " + DMY.format(d.hasta())
                + ", " + d.horaInicio() + "–" + d.horaFin() + ", " + dias.stream().sorted().map(dia -> DIAS[dia - 1]).collect(Collectors.joining(", "))
                + ": " + nombres(aulas));
    }

    @Transactional
    public ResultadoSinClase crearSinClase(SinClase d) {
        if (d == null || d.fecha() == null) throw ApiException.bad("Selecciona la fecha sin clases");
        reloj.razonable(d.fecha(), "La fecha sin clases no es válida");
        String motivo = d.motivo() == null || d.motivo().isBlank() ? null : AulaService.texto(d.motivo(), 160, "Motivo no válido");
        List<UUID> aulas = aulasVisibles(d.aulas());
        long marcas = db.count("SELECT count(*) FROM marca WHERE fecha=:fecha AND aula_id IN (:aulas)", Db.p("fecha", d.fecha(), "aulas", Db.ids(aulas)));
        if (marcas > 0 && !Boolean.TRUE.equals(d.confirmarRegistros())) return new ResultadoSinClase(true, marcas);
        for (UUID aula : aulas) db.run("INSERT INTO calendario_sin_clase(id,aula_id,fecha,motivo) VALUES(:id,:aula,:fecha,:motivo) ON CONFLICT(aula_id,fecha) DO UPDATE SET motivo=excluded.motivo", Db.p("id", UUID.randomUUID(), "aula", aula, "fecha", d.fecha(), "motivo", motivo));
        bitacora.registrar("CREAR", "sin_clases", UUID.randomUUID(), "Marcó día sin clases " + DMY.format(d.fecha()) + ": " + nombres(aulas)
                + (motivo == null ? "" : ". Motivo: " + motivo));
        return new ResultadoSinClase(false, marcas);
    }

    @Transactional
    public void eliminarSinClase(UUID aula, LocalDate fecha) {
        aulasVisibles(List.of(aula));
        int borradas = db.run("DELETE FROM calendario_sin_clase WHERE aula_id=:aula AND fecha=:fecha", Db.p("aula", aula, "fecha", fecha));
        // Volver a contar un día como clase puede crear faltas: debe quedar anotado quién lo hizo.
        if (borradas > 0) bitacora.registrar("ELIMINAR", "sin_clases", aula, "Restableció las clases del " + DMY.format(fecha) + ": " + nombres(List.of(aula)));
    }

    /** Nombres de las aulas; con muchas se resume para que quepa en la bitácora. */
    private String nombres(List<UUID> aulas) {
        List<String> all = db.list("SELECT nombre FROM aula WHERE id IN (:aulas) ORDER BY nombre", Db.p("aulas", Db.ids(aulas)))
                .stream().map(r -> (String) r.get("nombre")).toList();
        return String.join(", ", all.subList(0, Math.min(6, all.size()))) + (all.size() > 6 ? " y " + (all.size() - 6) + " más" : "");
    }

    /** Programaciones agrupadas como se crearon: un bloque = aula + periodo + horario, con sus días. */
    public List<Map<String, Object>> clases(UUID aulaId) {
        UsuarioActual user = Actual.usuario();
        if (aulaId != null && !user.veAula(aulaId)) throw ApiException.forbidden("Esa aula no está asignada a tu usuario");
        LocalDate hoy = reloj.hoy();
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> r : db.list("""
                SELECT h.aula_id AS "aulaId", a.nombre AS aula, h.fecha_inicio AS desde, h.fecha_fin AS hasta,
                       h.hora_inicio AS "horaInicio", h.hora_fin AS "horaFin",
                       string_agg(CAST(h.dia_semana AS text), ',' ORDER BY h.dia_semana) AS dias,
                       string_agg(CAST(h.id AS text), ',') AS ids
                  FROM calendario_clase h JOIN aula a ON a.id = h.aula_id
                 WHERE (:todas OR h.aula_id IN (:aulas)) AND (CAST(:aula AS uuid) IS NULL OR h.aula_id = CAST(:aula AS uuid))
                 GROUP BY h.aula_id, a.nombre, h.fecha_inicio, h.fecha_fin, h.hora_inicio, h.hora_fin
                 ORDER BY h.fecha_fin < :hoy, a.nombre, h.fecha_inicio, h.hora_inicio
                """, Db.p("todas", user.todasLasAulas(), "aulas", Db.ids(user.aulas()), "aula", aulaId, "hoy", hoy))) {
            Map<String, Object> row = new LinkedHashMap<>(r);
            row.put("dias", Arrays.stream(((String) r.get("dias")).split(",")).map(Integer::valueOf).toList());
            row.put("ids", Arrays.asList(((String) r.get("ids")).split(",")));
            LocalDate hasta = (LocalDate) r.get("hasta");
            row.put("estado", hasta.isBefore(hoy) ? "TERMINADO" : ((LocalDate) r.get("desde")).isAfter(hoy) ? "PROXIMO" : "VIGENTE");
            out.add(row);
        }
        return out;
    }

    /** Cambia la fecha final de un bloque: sirve para extender el periodo o para acortarlo. */
    @Transactional
    public void cambiarFin(CambiarFin d) {
        if (d == null || d.hasta() == null) throw ApiException.bad("Indica la nueva fecha final");
        reloj.razonable(d.hasta(), "La fecha final no es válida");
        List<Map<String, Object>> filas = filas(d.ids());
        for (Map<String, Object> f : filas) {
            LocalDate desde = (LocalDate) f.get("desde");
            if (d.hasta().isBefore(desde)) throw ApiException.bad("La fecha final no puede ser anterior al inicio (" + DMY.format(desde) + ")");
            if (ChronoUnit.DAYS.between(desde, d.hasta()) > 400) throw ApiException.bad("El periodo máximo es de 400 días");
        }
        List<UUID> ids = filas.stream().map(f -> (UUID) f.get("id")).toList();
        for (Map<String, Object> f : filas)
            verificarCruces((UUID) f.get("aulaId"), List.of(((Number) f.get("dia")).intValue()), (LocalDate) f.get("desde"), d.hasta(),
                    LocalTime.parse((String) f.get("horaInicio")), LocalTime.parse((String) f.get("horaFin")), ids);
        db.run("UPDATE calendario_clase SET fecha_fin = :hasta WHERE id IN (:ids)", Db.p("hasta", d.hasta(), "ids", ids));
        Map<String, Object> f = filas.get(0);
        bitacora.registrar("EDITAR", "horario", (UUID) f.get("id"), "Cambió el fin de las clases de " + f.get("aula") + " ("
                + f.get("horaInicio") + "–" + f.get("horaFin") + ") del " + DMY.format((LocalDate) f.get("hasta")) + " al " + DMY.format(d.hasta()));
    }

    /**
     * Quita un bloque desde hoy. Los días ya pasados se conservan: borrarlos cambiaría faltas
     * que ya se contaron. Un bloque que todavía no empieza se borra completo.
     */
    @Transactional
    public ResultadoEliminar eliminar(Seleccion d) {
        List<Map<String, Object>> filas = filas(d == null ? null : d.ids());
        LocalDate hoy = reloj.hoy();
        int eliminadas = 0, recortadas = 0;
        for (Map<String, Object> f : filas) {
            LocalDate desde = (LocalDate) f.get("desde"), hasta = (LocalDate) f.get("hasta");
            if (hasta.isBefore(hoy)) continue;
            if (!desde.isBefore(hoy)) { db.run("DELETE FROM calendario_clase WHERE id = :id", Db.p("id", f.get("id"))); eliminadas++; }
            else { db.run("UPDATE calendario_clase SET fecha_fin = :fin WHERE id = :id", Db.p("fin", hoy.minusDays(1), "id", f.get("id"))); recortadas++; }
        }
        if (eliminadas + recortadas == 0) throw ApiException.bad("Esas clases ya terminaron; se conservan como historial");
        Map<String, Object> f = filas.get(0);
        bitacora.registrar("ELIMINAR", "horario", (UUID) f.get("id"), "Quitó clases de " + f.get("aula") + " ("
                + f.get("horaInicio") + "–" + f.get("horaFin") + ", " + DMY.format((LocalDate) f.get("desde")) + " al " + DMY.format((LocalDate) f.get("hasta")) + ") desde " + DMY.format(hoy));
        return new ResultadoEliminar(eliminadas, recortadas);
    }

    private List<Map<String, Object>> filas(List<UUID> ids) {
        if (ids == null || ids.isEmpty()) throw ApiException.bad("Selecciona las clases");
        List<Map<String, Object>> filas = db.list("""
                SELECT h.id, h.aula_id AS "aulaId", a.nombre AS aula, h.dia_semana AS dia, h.fecha_inicio AS desde, h.fecha_fin AS hasta,
                       h.hora_inicio AS "horaInicio", h.hora_fin AS "horaFin"
                  FROM calendario_clase h JOIN aula a ON a.id = h.aula_id WHERE h.id IN (:ids)
                """, Db.p("ids", Db.ids(ids)));
        if (filas.size() != new HashSet<>(ids).size()) throw ApiException.notFound("Algunas clases ya no existen; recarga la página");
        aulasVisibles(filas.stream().map(f -> (UUID) f.get("aulaId")).distinct().toList());
        return filas;
    }

    /** Dos clases de la misma aula no pueden cruzarse en día y hora dentro de periodos que se tocan. */
    private void verificarCruces(UUID aula, List<Integer> dias, LocalDate desde, LocalDate hasta, LocalTime inicio, LocalTime fin, List<UUID> excluir) {
        db.one("""
                SELECT a.nombre AS aula, h.dia_semana AS dia, h.fecha_inicio AS desde, h.fecha_fin AS hasta,
                       h.hora_inicio AS "horaInicio", h.hora_fin AS "horaFin"
                  FROM calendario_clase h JOIN aula a ON a.id = h.aula_id
                 WHERE h.aula_id = :aula AND h.dia_semana IN (:dias) AND h.fecha_inicio <= :hasta AND h.fecha_fin >= :desde
                   AND h.hora_inicio < :fin AND h.hora_fin > :inicio AND h.id NOT IN (:excluir)
                 ORDER BY h.fecha_inicio LIMIT 1
                """, Db.p("aula", aula, "dias", dias, "desde", desde, "hasta", hasta, "inicio", inicio, "fin", fin, "excluir", Db.ids(excluir)))
            .ifPresent(c -> { throw ApiException.conflict("Se cruza con otra clase de " + c.get("aula") + ": los "
                    + DIAS[((Number) c.get("dia")).intValue() - 1] + " de " + c.get("horaInicio") + " a " + c.get("horaFin") + ", del "
                    + DMY.format((LocalDate) c.get("desde")) + " al " + DMY.format((LocalDate) c.get("hasta"))
                    + ". Cambia el horario o ajusta esa programación."); });
    }

    private static void validarHoras(LocalTime inicio, LocalTime fin) {
        if (inicio == null || fin == null || !fin.isAfter(inicio)) throw ApiException.bad("Indica horas válidas de inicio y fin");
    }
}
