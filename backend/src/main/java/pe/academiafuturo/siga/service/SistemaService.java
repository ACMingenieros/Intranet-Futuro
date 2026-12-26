package pe.academiafuturo.siga.service;

import java.time.LocalDate;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.academiafuturo.siga.common.*;
import pe.academiafuturo.siga.security.Actual;
import pe.academiafuturo.siga.security.Permiso;
import pe.academiafuturo.siga.security.UsuarioActual;

/** Inicio, bitácora y ajustes generales. */
@Service
public class SistemaService {
    private static final int PAGINA = 50;
    private final Db db;
    private final Reloj reloj;
    private final Auditoria bitacora;

    public SistemaService(Db db, Reloj reloj, Auditoria bitacora) {
        this.db = db;
        this.reloj = reloj;
        this.bitacora = bitacora;
    }

    public Map<String, Object> inicio() {
        UsuarioActual user = Actual.usuario();
        var p = Db.p("todas", user.todasLasAulas(), "aulas", Db.ids(user.aulas()), "hoy", reloj.hoy());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("fecha", reloj.hoy());
        out.put("aulas", !user.puede(Permiso.AULAS_VER) ? List.of() : db.list("""
                SELECT a.id, a.nombre, a.hora_entrada AS "horaEntrada",
                       count(s.id) AS alumnos,
                       count(m.id) FILTER (WHERE m.estado = 'ASISTIO') AS asistidos,
                       count(m.id) FILTER (WHERE m.estado = 'TARDANZA') AS tardanzas
                  FROM aula a
                  LEFT JOIN alumno s ON s.aula_id = a.id AND s.estado = 'ACTIVA'
                  LEFT JOIN marca m ON m.alumno_id = s.id AND m.fecha = :hoy
                 WHERE a.activa AND (:todas OR a.id IN (:aulas))
                 GROUP BY a.id ORDER BY a.nombre
                """, p));
        out.put("justificacionesPendientes", db.count("""
                SELECT count(*) FROM justificacion j JOIN alumno s ON s.id = j.alumno_id
                 WHERE j.estado = 'PENDIENTE' AND (:todas OR s.aula_id IN (:aulas))
                """, p));
        if (user.puede(Permiso.PAGOS_VER)) {
            out.put("deuda", db.require("""
                    SELECT count(DISTINCT alumno_id) AS alumnos, coalesce(sum(monto - pagado), 0) AS monto
                      FROM v_cargo WHERE NOT anulado AND pagado < monto AND vence < :hoy
                    """, p, "Sin datos"));
            out.put("cobradoMes", db.require("""
                    SELECT coalesce(sum(monto), 0) AS monto FROM pago
                     WHERE anulado_en IS NULL AND fecha >= :mes AND fecha <= :hoy
                    """, Db.p("mes", reloj.hoy().withDayOfMonth(1), "hoy", reloj.hoy()), "Sin datos").get("monto"));
        }
        if (user.puede(Permiso.MATADERO_VER)) {
            out.put("mataderosAbiertos", db.list("""
                    SELECT m.id, m.fecha, m.titulo FROM matadero m
                     WHERE m.estado = 'ABIERTO' AND (:todas OR NOT EXISTS (SELECT 1 FROM matadero_aula x WHERE x.matadero_id = m.id)
                           OR EXISTS (SELECT 1 FROM matadero_aula x WHERE x.matadero_id = m.id AND x.aula_id IN (:aulas)))
                     ORDER BY m.fecha DESC LIMIT 8
                    """, p));
        }
        return out;
    }

    public Map<String, Object> bitacora(LocalDate desde, LocalDate hasta, String usuario, String accion, String entidad,
                                        String texto, int pagina) {
        int page = Math.max(0, Math.min(pagina, 100000));
        var p = Db.p("desde", desde == null ? null : desde.toString(), "hasta", hasta == null ? null : hasta.toString(),
                "usuario", Texto.limpio(usuario), "accion", Texto.limpio(accion), "entidad", Texto.limpio(entidad),
                "texto", Texto.limpio(texto), "zona", reloj.zona().getId());
        String where = """
                 FROM bitacora
                WHERE (CAST(:desde AS date) IS NULL OR CAST(fecha AT TIME ZONE :zona AS date) >= CAST(:desde AS date))
                  AND (CAST(:hasta AS date) IS NULL OR CAST(fecha AT TIME ZONE :zona AS date) <= CAST(:hasta AS date))
                  AND (CAST(:usuario AS text) IS NULL OR usuario = CAST(:usuario AS text))
                  AND (CAST(:accion AS text) IS NULL OR accion = CAST(:accion AS text))
                  AND (CAST(:entidad AS text) IS NULL OR entidad = CAST(:entidad AS text))
                  AND (CAST(:texto AS text) IS NULL OR strpos(lower(descripcion), lower(CAST(:texto AS text))) > 0)
                """;
        long total = db.count("SELECT count(*) " + where, p);
        p.put("salto", (long) page * PAGINA);
        var rows = db.list("""
                SELECT id, fecha, usuario, rol, accion, entidad, descripcion, CAST(antes AS text) AS antes,
                       CAST(despues AS text) AS despues, ip
                """ + where + " ORDER BY id DESC LIMIT " + PAGINA + " OFFSET :salto", p);
        return Map.of("total", total, "porPagina", PAGINA, "pagina", page, "filas", rows,
                "usuarios", column("usuario"), "acciones", column("accion"), "entidades", column("entidad"));
    }

    private List<Object> column(String name) {
        // name solo recibe nombres de columna fijos
        return db.list("SELECT DISTINCT " + name + " AS v FROM bitacora ORDER BY 1").stream().map(r -> r.get("v")).toList();
    }

    @Transactional
    public void guardarNombre(String nombre) {
        String value = AulaService.texto(nombre, 120, "Escribe el nombre de la academia");
        var before = db.require("SELECT nombre_academia AS nombre FROM ajustes WHERE id = 1", Db.p(), "Faltan los ajustes");
        db.run("UPDATE ajustes SET nombre_academia = :n WHERE id = 1", Db.p("n", value));
        bitacora.registrar("EDITAR", "ajustes", 1, "Cambió el nombre de la academia a " + value, before, Map.of("nombre", value));
    }
}
