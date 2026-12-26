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

/**
 * Falta = alumno activo sin marca en una lista cerrada (aula con horario ese día, ya terminado)
 * que sí tuvo marcas. Lista cerrada sin ninguna marca = SIN_TOMA: no hay faltas inventadas.
 */
@Service
public class AsistenciaService {
    private final Db db;
    private final Reloj reloj;
    private final Auditoria bitacora;

    public AsistenciaService(Db db, Reloj reloj, Auditoria bitacora) {
        this.db = db;
        this.reloj = reloj;
        this.bitacora = bitacora;
    }

    public record Correccion(UUID alumnoId, LocalDate fecha, String estado, LocalTime hora, String motivo) {
    }

    public record Justificar(UUID alumnoId, LocalDate fecha, String motivo) {
    }

    private Map<String, Object> alcance(UUID aulaId) {
        UsuarioActual user = Actual.usuario();
        if (aulaId != null && !user.veAula(aulaId)) throw ApiException.forbidden("Esa aula no está asignada a tu usuario");
        return Db.p("todas", user.todasLasAulas() && aulaId == null,
                "aulas", Db.ids(aulaId != null ? List.of(aulaId) : user.aulas()), "hoy", reloj.hoy());
    }

    /** Estado de cada alumno en una fecha. */
    public List<Map<String, Object>> dia(LocalDate fecha, UUID aulaId) {
        var p = alcance(aulaId);
        p.put("fecha", fecha == null ? reloj.hoy() : fecha);
        return db.list("""
                SELECT s.id AS "alumnoId", s.dni, s.nombres, s.apellidos, a.id AS "aulaId", a.nombre AS aula,
                       m.hora, m.origen, j.estado AS justificacion,
                       CASE WHEN m.estado IS NOT NULL THEN m.estado
                            WHEN j.estado = 'APROBADA' THEN 'JUSTIFICADA'
                            WHEN lista_cerrada(a.id, :fecha) AND s.activo_desde <= :fecha AND (s.retirado_en IS NULL OR :fecha < s.retirado_en)
                                 AND EXISTS (SELECT 1 FROM marca x WHERE x.aula_id = a.id AND x.fecha = :fecha) THEN 'FALTA'
                            WHEN lista_cerrada(a.id, :fecha) THEN 'SIN_TOMA'
                            ELSE 'SIN_MARCA' END AS estado
                  FROM alumno s
                  JOIN v_tramo_aula t ON t.alumno_id = s.id AND t.desde <= :fecha AND (t.hasta IS NULL OR :fecha < t.hasta)
                  LEFT JOIN marca m ON m.alumno_id = s.id AND m.fecha = :fecha
                  JOIN aula a ON a.id = coalesce(m.aula_id, t.aula_id)
                  LEFT JOIN justificacion j ON j.alumno_id = s.id AND j.fecha = :fecha AND j.estado <> 'RECHAZADA'
                 WHERE (m.id IS NOT NULL OR (s.activo_desde <= :fecha AND (s.retirado_en IS NULL OR :fecha < s.retirado_en)))
                   AND (m.id IS NOT NULL OR hay_clase(a.id, :fecha))
                   AND (:todas OR a.id IN (:aulas))
                 ORDER BY a.nombre, s.apellidos, s.nombres
                """, p);
    }

    /** Indica si alguna de las aulas visibles tiene clases en una fecha. */
    public boolean hayClase(LocalDate fecha, UUID aulaId) {
        var p = alcance(aulaId);
        p.put("fecha", fecha == null ? reloj.hoy() : fecha);
        return db.count("SELECT count(*) FROM aula a WHERE (:todas OR a.id IN (:aulas)) AND hay_clase(a.id,:fecha)", p) > 0;
    }

    /** Totales por alumno en un rango. */
    public List<Map<String, Object>> resumen(LocalDate desde, LocalDate hasta, UUID aulaId) {
        var p = alcance(aulaId);
        LocalDate to = hasta == null ? reloj.hoy() : hasta;
        LocalDate from = desde == null ? to.withDayOfMonth(1) : desde;
        if (from.isAfter(to)) throw ApiException.bad("La fecha inicial es posterior a la final");
        if (ChronoUnit.DAYS.between(from, to) > 400) throw ApiException.bad("El rango máximo es de 400 días");
        p.put("desde", from);
        p.put("hasta", to);
        return db.list("""
                WITH clase AS (
                    SELECT a.id AS aula_id, CAST(d AS date) AS fecha FROM aula a
                      CROSS JOIN generate_series(CAST(:desde AS date), CAST(:hasta AS date), interval '1 day') d
                     WHERE lista_cerrada(a.id, CAST(d AS date))
                ),
                esperado AS (
                    SELECT s.id AS alumno_id, c.aula_id, c.fecha FROM alumno s
                      JOIN v_tramo_aula t ON t.alumno_id = s.id
                      JOIN clase c ON c.aula_id = t.aula_id AND c.fecha >= t.desde AND (t.hasta IS NULL OR c.fecha < t.hasta)
                     WHERE c.fecha < :hoy AND s.activo_desde <= c.fecha AND (s.retirado_en IS NULL OR c.fecha < s.retirado_en)
                ),
                ausencia AS (
                    SELECT e.alumno_id, count(*) AS faltas FROM esperado e
                     WHERE EXISTS (SELECT 1 FROM marca x WHERE x.aula_id = e.aula_id AND x.fecha = e.fecha)
                       AND NOT EXISTS (SELECT 1 FROM marca m WHERE m.alumno_id = e.alumno_id AND m.fecha = e.fecha)
                       AND NOT EXISTS (SELECT 1 FROM justificacion j WHERE j.alumno_id = e.alumno_id AND j.fecha = e.fecha
                                        AND j.estado = 'APROBADA')
                     GROUP BY e.alumno_id
                ),
                presencia AS (
                    SELECT alumno_id, count(*) FILTER (WHERE estado = 'ASISTIO') AS asistencias,
                           count(*) FILTER (WHERE estado = 'TARDANZA') AS tardanzas
                      FROM marca WHERE fecha BETWEEN :desde AND :hasta GROUP BY alumno_id
                ),
                justificadas AS (
                    SELECT j.alumno_id, count(*) AS justificadas FROM justificacion j
                     WHERE j.estado = 'APROBADA' AND j.fecha BETWEEN :desde AND :hasta
                       AND NOT EXISTS (SELECT 1 FROM marca m WHERE m.alumno_id = j.alumno_id AND m.fecha = j.fecha)
                     GROUP BY j.alumno_id
                )
                SELECT s.id AS "alumnoId", s.dni, s.nombres, s.apellidos, a.nombre AS aula,
                       coalesce(p.asistencias, 0) AS asistencias, coalesce(p.tardanzas, 0) AS tardanzas,
                       coalesce(f.faltas, 0) AS faltas, coalesce(j.justificadas, 0) AS justificadas
                  FROM alumno s JOIN aula a ON a.id = s.aula_id
                  LEFT JOIN presencia p ON p.alumno_id = s.id
                  LEFT JOIN ausencia f ON f.alumno_id = s.id
                  LEFT JOIN justificadas j ON j.alumno_id = s.id
                 WHERE (:todas OR s.aula_id IN (:aulas))
                   AND (s.estado = 'ACTIVA' OR p.alumno_id IS NOT NULL OR f.alumno_id IS NOT NULL)
                 ORDER BY a.nombre, s.apellidos, s.nombres
                """, p);
    }

    /** Corrección manual: crear, cambiar o quitar una marca. Siempre con motivo. */
    @Transactional
    public void corregir(Correccion c) {
        if (c.alumnoId() == null || c.fecha() == null) throw ApiException.bad("Faltan el alumno o la fecha");
        if (c.fecha().isAfter(reloj.hoy())) throw ApiException.bad("No se puede registrar asistencia en fechas futuras");
        String motivo = AulaService.texto(c.motivo(), 300, "Escribe el motivo de la corrección");
        String estado = c.estado();
        if (estado != null && !estado.equals("ASISTIO") && !estado.equals("TARDANZA"))
            throw ApiException.bad("Estado no válido");
        UsuarioActual user = Actual.usuario();
        var p = Db.p("alumno", c.alumnoId(), "fecha", c.fecha());
        Map<String, Object> alumno = db.require("""
                SELECT s.nombres, s.apellidos,
                       coalesce((SELECT aula_id FROM marca WHERE alumno_id = s.id AND fecha = :fecha),
                                (SELECT aula_id FROM v_tramo_aula t WHERE t.alumno_id = s.id AND t.desde <= :fecha
                                    AND (t.hasta IS NULL OR :fecha < t.hasta))) AS aula
                  FROM alumno s WHERE s.id = :alumno
                """, p, "Alumno no encontrado");
        UUID aula = (UUID) alumno.get("aula");
        if (aula == null) throw ApiException.bad("El alumno todavía no estaba registrado en esa fecha");
        if (!user.veAula(aula)) throw ApiException.forbidden("Ese alumno no es de tus aulas");
        p.put("aula", aula);
        if (estado != null && !Boolean.TRUE.equals(db.one("SELECT hay_clase(:aula,:fecha) AS clase", p).orElseThrow().get("clase")))
            throw ApiException.conflict("No hay clases programadas en esa aula para esa fecha; no se puede registrar asistencia.");
        Map<String, Object> before = db.one(
                "SELECT estado, hora, origen FROM marca WHERE alumno_id = :alumno AND fecha = :fecha FOR UPDATE", p).orElse(null);
        Map<String, Object> after = null;
        if (estado == null) {
            if (before == null) throw ApiException.bad("No hay una marca que quitar");
            db.run("DELETE FROM marca WHERE alumno_id = :alumno AND fecha = :fecha", p);
        } else {
            LocalTime hora = c.hora() != null ? c.hora()
                    : before != null ? LocalTime.parse((String) before.get("hora")) : null;
            if (hora == null) throw ApiException.bad("Indica la hora de llegada");
            p.putAll(Db.p("id", UUID.randomUUID(), "aula", aula, "hora", hora, "estado", estado, "user", user.id()));
            db.run("""
                    INSERT INTO marca (id, alumno_id, aula_id, fecha, hora, estado, origen, registrado_por)
                    VALUES (:id, :alumno, :aula, :fecha, :hora, :estado, 'MANUAL', :user)
                    ON CONFLICT (alumno_id, fecha) DO UPDATE
                       SET hora = excluded.hora, estado = excluded.estado, origen = 'MANUAL', registrado_por = excluded.registrado_por
                    """, p);
            after = Db.p("estado", estado, "hora", hora.toString(), "origen", "MANUAL", "motivo", motivo);
        }
        String who = alumno.get("apellidos") + ", " + alumno.get("nombres");
        bitacora.registrar("CORREGIR", "asistencia", c.alumnoId(),
                "Asistencia de " + who + " el " + c.fecha() + ": " + (before == null ? "sin marca" : before.get("estado"))
                        + " → " + (estado == null ? "sin marca" : estado) + ". Motivo: " + motivo, before, after);
    }

    public List<Map<String, Object>> justificaciones() {
        var p = alcance(null);
        return db.list("""
                SELECT j.id, j.fecha, j.motivo, j.estado, s.id AS "alumnoId", s.dni, s.nombres, s.apellidos,
                       a.nombre AS aula, c.nombre AS "creadoPor", r.nombre AS "resueltoPor"
                  FROM justificacion j JOIN alumno s ON s.id = j.alumno_id JOIN aula a ON a.id = s.aula_id
                  LEFT JOIN usuario c ON c.id = j.creado_por LEFT JOIN usuario r ON r.id = j.resuelto_por
                 WHERE (:todas OR s.aula_id IN (:aulas))
                 ORDER BY (j.estado = 'PENDIENTE') DESC, j.fecha DESC LIMIT 500
                """, p);
    }

    @Transactional
    public void justificar(Justificar d) {
        if (d.alumnoId() == null || d.fecha() == null) throw ApiException.bad("Faltan el alumno o la fecha");
        String motivo = AulaService.texto(d.motivo(), 300, "Escribe el motivo");
        Map<String, Object> p = Db.p("alumno", d.alumnoId(), "fecha", d.fecha());
        Map<String, Object> alumno = db.require("SELECT nombres, apellidos FROM alumno WHERE id = :alumno",
                p, "Alumno no encontrado");
        UUID aula = (UUID) db.one("""
                SELECT aula_id FROM v_tramo_aula
                 WHERE alumno_id = :alumno AND desde <= :fecha AND (hasta IS NULL OR :fecha < hasta)
                 ORDER BY desde DESC LIMIT 1
                """, p).map(row -> row.get("aula_id")).orElse(null);
        if (aula == null) throw ApiException.bad("El alumno no estaba asignado a un aula para esa fecha.");
        if (!Actual.usuario().veAula(aula)) throw ApiException.forbidden("Ese alumno no es de tus aulas");
        if (!Boolean.TRUE.equals(db.one("SELECT hay_clase(:aula,:fecha) AS clase", Db.p("aula", aula, "fecha", d.fecha()))
                .orElseThrow().get("clase")))
            throw ApiException.conflict("No hay clases programadas en el aula del alumno para esa fecha; no se puede registrar la justificación.");
        if (db.count("SELECT count(*) FROM justificacion WHERE alumno_id = :alumno AND fecha = :fecha AND estado <> 'RECHAZADA'", p) > 0)
            throw ApiException.conflict("Ya hay una justificación para ese alumno y fecha");
        UUID id = UUID.randomUUID();
        p.putAll(Db.p("id", id, "motivo", motivo, "user", Actual.usuario().id()));
        db.run("""
                INSERT INTO justificacion (id, alumno_id, fecha, motivo, estado, creado_por)
                VALUES (:id, :alumno, :fecha, :motivo, 'PENDIENTE', :user)
                """, p);
        bitacora.registrar("CREAR", "justificacion", id, "Registró justificación de " + alumno.get("apellidos") + ", "
                + alumno.get("nombres") + " para el " + d.fecha() + ": " + motivo);
    }

    @Transactional
    public void resolver(UUID id, boolean aprobar) {
        Map<String, Object> j = db.require("""
                SELECT j.estado, j.fecha, s.nombres, s.apellidos, s.aula_id AS aula FROM justificacion j JOIN alumno s ON s.id = j.alumno_id
                 WHERE j.id = :id FOR UPDATE OF j
                """, Db.p("id", id), "Justificación no encontrada");
        AlumnoService.exigirAula(j.get("aula"));
        if (!"PENDIENTE".equals(j.get("estado"))) throw ApiException.conflict("La justificación ya fue resuelta");
        String estado = aprobar ? "APROBADA" : "RECHAZADA";
        db.run("UPDATE justificacion SET estado = :estado, resuelto_por = :user, resuelto_en = now() WHERE id = :id",
                Db.p("estado", estado, "user", Actual.usuario().id(), "id", id));
        bitacora.registrar("RESOLVER", "justificacion", id, estado + ": justificación de " + j.get("apellidos") + ", "
                + j.get("nombres") + " del " + j.get("fecha"));
    }
}
