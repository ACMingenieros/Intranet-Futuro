package pe.academiafuturo.siga.service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.springframework.stereotype.Service;
import pe.academiafuturo.siga.common.ApiException;
import pe.academiafuturo.siga.common.Db;
import pe.academiafuturo.siga.common.Reloj;
import pe.academiafuturo.siga.security.Actual;

/**
 * Portal del alumno, solo lectura. El alumno sale siempre de la sesión (nunca de un parámetro), así nadie
 * puede pedir los datos de otro. Del ranking solo ve su propio puesto, nunca nombres ni notas de otros.
 * Solo cuentan mataderos cerrados: con uno abierto, la nota delataría la clave.
 */
@Service
public class PortalService {
    private final Db db;
    private final Reloj reloj;
    private final CuentaAlumnoService cuentas;

    public PortalService(Db db, Reloj reloj, CuentaAlumnoService cuentas) {
        this.db = db;
        this.reloj = reloj;
        this.cuentas = cuentas;
    }

    private static UUID yo() {
        UUID id = Actual.usuario().alumnoId();
        if (id == null) throw ApiException.forbidden("Solo para estudiantes");
        return id;
    }

    /** Datos del alumno y del ciclo de su aula actual: el ciclo define el periodo del ranking. */
    private Map<String, Object> alumno(UUID id) {
        return db.require("""
                SELECT s.nombres, s.apellidos, s.tipo_documento AS "tipoDocumento", s.dni, s.condicion, s.carrera, s.estado,
                       s.fecha_alta AS "fechaAlta", a.nombre AS aula, c.id AS "cicloId", c.nombre AS ciclo,
                       c.inicio AS "cicloInicio", c.fin AS "cicloFin"
                  FROM alumno s JOIN aula a ON a.id = s.aula_id LEFT JOIN ciclo_academico c ON c.id = a.ciclo_id
                 WHERE s.id = :id
                """, Db.p("id", id), "Alumno no encontrado");
    }

    /** Notas de mataderos cerrados del periodo, con el puesto de cada alumno en cada matadero. */
    private static final String NOTAS = """
            WITH m AS MATERIALIZED (
                SELECT m.id, m.fecha, m.titulo, (SELECT sum(q.puntos) FROM pregunta q WHERE q.matadero_id = m.id) AS maximo
                  FROM matadero m
                 WHERE m.estado = 'CERRADO'
                   AND (CAST(:inicio AS date) IS NULL OR m.fecha >= CAST(:inicio AS date))
                   AND (CAST(:fin AS date) IS NULL OR m.fecha <= CAST(:fin AS date))
            ), n AS (
                SELECT v.alumno_id, v.matadero_id, v.nota, m.maximo, m.fecha, m.titulo,
                       rank() OVER (PARTITION BY v.matadero_id ORDER BY v.nota DESC) AS puesto,
                       count(*) OVER (PARTITION BY v.matadero_id) AS participantes,
                       round(avg(v.nota) OVER (PARTITION BY v.matadero_id), 2) AS "promedioGeneral"
                  FROM v_nota v JOIN m ON m.id = v.matadero_id
            )
            """;

    private static Map<String, Object> periodo(Map<String, Object> a) {
        return Db.p("inicio", a.get("cicloInicio") == null ? null : a.get("cicloInicio").toString(),
                "fin", a.get("cicloFin") == null ? null : a.get("cicloFin").toString(),
                "ciclo", a.get("cicloId") == null ? null : a.get("cicloId").toString());
    }

    public Map<String, Object> resumen() {
        UUID id = yo();
        Map<String, Object> a = alumno(id);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("alumno", a);
        out.put("academia", db.require("SELECT nombre_academia AS n FROM ajustes WHERE id = 1", Db.p(), "Faltan los ajustes").get("n"));
        out.put("asistencia", asistencia(null, null).get("totales"));
        Map<String, Object> general = ranking();
        out.put("ranking", general.get("yo"));
        out.put("esperados", general.get("esperados"));
        out.put("noRendidos", general.get("noRendidos"));
        out.put("claveEsDocumento", cuentas.usaDocumento(id));
        return out;
    }

    /** Una fila por día de clase ya cerrado (o con marca) en el rango, y los totales. */
    public Map<String, Object> asistencia(LocalDate desde, LocalDate hasta) {
        UUID id = yo();
        Map<String, Object> a = alumno(id);
        LocalDate to = hasta == null || hasta.isAfter(reloj.hoy()) ? reloj.hoy() : hasta;
        LocalDate from = desde != null ? desde
                : a.get("cicloInicio") != null ? (LocalDate) a.get("cicloInicio") : (LocalDate) a.get("fechaAlta");
        if (from.isAfter(to)) from = to;
        if (ChronoUnit.DAYS.between(from, to) > 400) from = to.minusDays(400);
        var dias = db.list("""
                WITH dia AS (
                    SELECT CAST(d AS date) AS fecha
                      FROM generate_series(CAST(:desde AS date), CAST(:hasta AS date), interval '1 day') d
                ), fila AS (
                    SELECT x.fecha, m.hora, j.estado AS justificacion,
                           CASE WHEN m.estado IS NOT NULL THEN m.estado
                                WHEN j.estado = 'APROBADA' THEN 'JUSTIFICADA'
                                WHEN lista_cerrada(t.aula_id, x.fecha) AND s.activo_desde <= x.fecha
                                     AND (s.retirado_en IS NULL OR x.fecha < s.retirado_en)
                                     AND EXISTS (SELECT 1 FROM marca o WHERE o.aula_id = t.aula_id AND o.fecha = x.fecha)
                                     THEN 'FALTA' END AS estado
                      FROM dia x
                      JOIN alumno s ON s.id = :id
                      JOIN v_tramo_aula t ON t.alumno_id = s.id AND t.desde <= x.fecha AND (t.hasta IS NULL OR x.fecha < t.hasta)
                      LEFT JOIN marca m ON m.alumno_id = s.id AND m.fecha = x.fecha
                      LEFT JOIN justificacion j ON j.alumno_id = s.id AND j.fecha = x.fecha AND j.estado <> 'RECHAZADA'
                )
                SELECT fecha, hora, estado, justificacion FROM fila WHERE estado IS NOT NULL ORDER BY fecha DESC
                """, Db.p("id", id, "desde", from, "hasta", to));
        Map<String, Integer> totales = new LinkedHashMap<>();
        for (String e : List.of("ASISTIO", "TARDANZA", "FALTA", "JUSTIFICADA")) totales.put(e, 0);
        dias.forEach(d -> totales.merge((String) d.get("estado"), 1, Integer::sum));
        int clases = totales.values().stream().mapToInt(Integer::intValue).sum();
        Map<String, Object> resumen = new LinkedHashMap<>(totales);
        resumen.put("clases", clases);
        resumen.put("porcentaje", clases == 0 ? null
                : Math.round(100.0 * (totales.get("ASISTIO") + totales.get("TARDANZA") + totales.get("JUSTIFICADA")) / clases));
        return Map.of("desde", from, "hasta", to, "dias", dias, "totales", resumen);
    }

    /** Mataderos cerrados que rindió, con su nota, su puesto y el promedio de todos. */
    public List<Map<String, Object>> mataderos() {
        UUID id = yo();
        var p = periodo(alumno(id));
        p.put("id", id);
        return db.list(NOTAS + """
                SELECT n.matadero_id AS id, n.fecha, n.titulo, n.nota, n.maximo, n.puesto, n.participantes, n."promedioGeneral"
                  FROM n WHERE n.alumno_id = :id ORDER BY n.fecha DESC, n.titulo
                """, p);
    }

    /** Detalle de un matadero cerrado que rindió: aciertos y puntos por curso. */
    public Map<String, Object> matadero(UUID mataderoId) {
        UUID id = yo();
        var p = Db.p("id", id, "m", mataderoId, "inicio", null, "fin", null);
        Map<String, Object> mio = db.one(NOTAS + """
                SELECT n.matadero_id AS id, n.fecha, n.titulo, n.nota, n.maximo, n.puesto, n.participantes, n."promedioGeneral"
                  FROM n WHERE n.alumno_id = :id AND n.matadero_id = :m
                """, p).orElseThrow(() -> ApiException.notFound("No rendiste ese matadero o todavía no está cerrado"));
        mio.put("cursos", db.list("""
                SELECT c.nombre AS curso, count(*) AS preguntas,
                       count(*) FILTER (WHERE substr(h.respuestas, q.numero, 1) = q.correcta) AS correctas,
                       count(*) FILTER (WHERE substr(h.respuestas, q.numero, 1) IN ('', '-')) AS blancos,
                       sum(CASE WHEN substr(h.respuestas, q.numero, 1) = q.correcta THEN q.puntos
                                WHEN substr(h.respuestas, q.numero, 1) IN ('', '-') THEN 0
                                ELSE -q.penalidad END) AS puntos,
                       sum(q.puntos) AS maximo
                  FROM hoja_respuesta h JOIN pregunta q ON q.matadero_id = h.matadero_id JOIN curso c ON c.id = q.curso_id
                 WHERE h.matadero_id = :m AND h.alumno_id = :id
                 GROUP BY c.nombre ORDER BY c.nombre
                """, p));
        return mio;
    }

    /**
     * Ranking general del ciclo: promedio en escala de 0 a 20 de los mataderos cerrados que rindió cada alumno
     * (así pesan igual mataderos con distinto puntaje máximo). Empate: gana quien rindió más.
     * Además informa cuántos mataderos cerrados le tocaban y cuántos no rindió: es solo un marcador, los no
     * rendidos no cuentan como cero en el promedio.
     */
    public Map<String, Object> ranking() {
        UUID id = yo();
        Map<String, Object> a = alumno(id);
        var p = periodo(a);
        p.put("id", id);
        var filas = db.list(NOTAS + """
                , g AS (
                    SELECT n.alumno_id, round(avg(CASE WHEN n.maximo > 0 THEN n.nota * 20 / n.maximo END), 2) AS promedio,
                           count(*) AS rendidos
                      FROM n JOIN alumno s ON s.id = n.alumno_id JOIN aula a ON a.id = s.aula_id
                     WHERE CAST(:ciclo AS uuid) IS NULL OR a.ciclo_id = CAST(:ciclo AS uuid)
                     GROUP BY n.alumno_id
                ), r AS (
                    SELECT g.*, rank() OVER (ORDER BY g.promedio DESC NULLS LAST, g.rendidos DESC) AS puesto,
                           count(*) OVER () AS total
                      FROM g
                )
                SELECT r.puesto, r.total, r.promedio, r.rendidos FROM r WHERE r.alumno_id = :id
                """, p);
        int esperados = (int) db.count("""
                SELECT count(*) FROM matadero m JOIN alumno s ON s.id = :id
                 WHERE m.estado = 'CERRADO'
                   AND (CAST(:inicio AS date) IS NULL OR m.fecha >= CAST(:inicio AS date))
                   AND (CAST(:fin AS date) IS NULL OR m.fecha <= CAST(:fin AS date)) AND
                """ + MataderoService.LE_TOCABA, p);
        Map<String, Object> yo = filas.isEmpty() ? null : new LinkedHashMap<>(filas.getFirst());
        int rendidos = yo == null ? 0 : ((Number) yo.get("rendidos")).intValue();
        esperados = Math.max(esperados, rendidos);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("ciclo", a.get("ciclo"));
        out.put("yo", yo);
        out.put("esperados", esperados);
        out.put("noRendidos", esperados - rendidos);
        if (yo != null) {
            yo.put("esperados", esperados);
            yo.put("noRendidos", esperados - rendidos);
        }
        return out;
    }
}
