package pe.academiafuturo.siga.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.academiafuturo.siga.common.*;
import pe.academiafuturo.siga.security.Actual;
import pe.academiafuturo.siga.security.Permiso;
import pe.academiafuturo.siga.security.UsuarioActual;

/**
 * Mataderos: preguntas del director, alternativas marcadas por alumno y nota calculada en la base (v_nota).
 * Un usuario que no gestiona mataderos nunca recibe la clave, ni las notas mientras el matadero esté abierto,
 * porque con pocas preguntas la nota revela la clave.
 */
@Service
public class MataderoService {
    public static final int MAX_PREGUNTAS = 50;
    private static final BigDecimal MAX_PUNTOS = new BigDecimal("1000");
    private final Db db;
    private final Reloj reloj;
    private final Auditoria bitacora;

    public MataderoService(Db db, Reloj reloj, Auditoria bitacora) {
        this.db = db;
        this.reloj = reloj;
        this.bitacora = bitacora;
    }

    public record Pregunta(UUID cursoId, String enunciado, String correcta, BigDecimal puntos, BigDecimal penalidad) {
    }

    public record Datos(LocalDate fecha, String titulo, List<UUID> aulaIds, List<Pregunta> preguntas) {
    }

    public record Hoja(UUID alumnoId, String respuestas, Integer version) {
    }

    public record Guardar(String origen, List<Hoja> hojas) {
    }

    public record Curso(String nombre, Boolean activo) {
    }

    // ---------- Cursos ----------

    public List<Map<String, Object>> cursos() {
        return db.list("SELECT id, nombre, activo FROM curso ORDER BY activo DESC, nombre");
    }

    @Transactional
    public UUID guardarCurso(UUID id, Curso d) {
        String nombre = AulaService.texto(d.nombre(), 80, "Escribe el nombre del curso");
        if (db.count("SELECT count(*) FROM curso WHERE lower(nombre) = lower(:n) AND id IS DISTINCT FROM CAST(:id AS uuid)",
                Db.p("n", nombre, "id", id == null ? null : id.toString())) > 0)
            throw ApiException.conflict("Ese curso ya existe");
        var p = Db.p("nombre", nombre, "activo", d.activo() == null || d.activo());
        Map<String, Object> before = null;
        if (id == null) {
            id = UUID.randomUUID();
            p.put("id", id);
            db.run("INSERT INTO curso (id, nombre, activo) VALUES (:id, :nombre, :activo)", p);
        } else {
            before = db.require("SELECT nombre, activo FROM curso WHERE id = :id", Db.p("id", id), "Curso no encontrado");
            p.put("id", id);
            db.run("UPDATE curso SET nombre = :nombre, activo = :activo WHERE id = :id", p);
        }
        bitacora.registrar(before == null ? "CREAR" : "EDITAR", "curso", id,
                (before == null ? "Creó" : "Editó") + " el curso " + nombre, before, d);
        return id;
    }

    // ---------- Consulta ----------

    private static boolean gestiona() {
        return Actual.usuario().puede(Permiso.MATADERO_GESTIONAR);
    }

    private static final String VISIBLE = """
            (:todas OR NOT EXISTS (SELECT 1 FROM matadero_aula x WHERE x.matadero_id = m.id)
              OR EXISTS (SELECT 1 FROM matadero_aula x WHERE x.matadero_id = m.id AND x.aula_id IN (:aulas)))
            """;

    /**
     * Condición SQL «al alumno s le tocaba rendir el matadero m»: estaba activo ese día y su aula de ese día
     * (según su historial) recibió el matadero (sin aulas asignadas = todas). Si lo rindió, también cuenta.
     * Sirve para el marcador «no rindió X de Y»; no cambia ninguna nota ni el orden del ranking.
     */
    public static final String LE_TOCABA = """
            (EXISTS (SELECT 1 FROM hoja_respuesta h WHERE h.matadero_id = m.id AND h.alumno_id = s.id)
             OR (s.activo_desde IS NOT NULL AND s.activo_desde <= m.fecha
                 AND (s.retirado_en IS NULL OR m.fecha < s.retirado_en)
                 AND EXISTS (SELECT 1 FROM v_tramo_aula t
                              WHERE t.alumno_id = s.id AND t.desde <= m.fecha AND (t.hasta IS NULL OR m.fecha < t.hasta)
                                AND (NOT EXISTS (SELECT 1 FROM matadero_aula x WHERE x.matadero_id = m.id)
                                     OR EXISTS (SELECT 1 FROM matadero_aula x
                                                 WHERE x.matadero_id = m.id AND x.aula_id = t.aula_id)))))
            """;

    private Map<String, Object> alcance() {
        UsuarioActual user = Actual.usuario();
        return Db.p("todas", user.todasLasAulas(), "aulas", Db.ids(user.aulas()));
    }

    public List<Map<String, Object>> listar(LocalDate desde, LocalDate hasta, UUID aulaId, String estado) {
        var p = alcance();
        p.put("desde", desde == null ? null : desde.toString());
        p.put("hasta", hasta == null ? null : hasta.toString());
        p.put("aulaId", aulaId);
        p.put("estado", estado == null || estado.isBlank() ? null : estado);
        return db.list("""
                SELECT m.id, m.fecha, m.titulo, m.estado,
                       (SELECT count(*) FROM pregunta q WHERE q.matadero_id = m.id) AS preguntas,
                       (SELECT sum(puntos) FROM pregunta q WHERE q.matadero_id = m.id) AS maximo,
                       (SELECT string_agg(DISTINCT c.nombre, ', ') FROM pregunta q JOIN curso c ON c.id = q.curso_id
                         WHERE q.matadero_id = m.id) AS cursos,
                       (SELECT string_agg(a.nombre, ', ' ORDER BY a.nombre) FROM matadero_aula x JOIN aula a ON a.id = x.aula_id
                         WHERE x.matadero_id = m.id) AS aulas,
                       (SELECT count(*) FROM hoja_respuesta h JOIN alumno s ON s.id = h.alumno_id
                         WHERE h.matadero_id = m.id AND (:todas OR s.aula_id IN (:aulas))) AS hojas
                  FROM matadero m
                 WHERE (CAST(:desde AS date) IS NULL OR m.fecha >= CAST(:desde AS date))
                   AND (CAST(:hasta AS date) IS NULL OR m.fecha <= CAST(:hasta AS date))
                   AND (CAST(:estado AS text) IS NULL OR m.estado = CAST(:estado AS text))
                   AND (CAST(:aulaId AS uuid) IS NULL OR NOT EXISTS (SELECT 1 FROM matadero_aula x WHERE x.matadero_id = m.id)
                        OR EXISTS (SELECT 1 FROM matadero_aula x WHERE x.matadero_id = m.id AND x.aula_id = CAST(:aulaId AS uuid)))
                   AND
                """ + VISIBLE + " ORDER BY m.fecha DESC, m.creado_en DESC LIMIT 500", p);
    }

    private Map<String, Object> cabecera(UUID id, boolean lock) {
        var p = alcance();
        p.put("id", id);
        return db.require("SELECT m.id, m.fecha, m.titulo, m.estado FROM matadero m WHERE m.id = :id AND " + VISIBLE
                + (lock ? " FOR UPDATE OF m" : ""), p, "Matadero no encontrado");
    }

    private List<Map<String, Object>> preguntas(UUID id) {
        return db.list("""
                SELECT q.numero, q.curso_id AS "cursoId", c.nombre AS curso, q.enunciado, q.correcta, q.puntos, q.penalidad
                  FROM pregunta q JOIN curso c ON c.id = q.curso_id WHERE q.matadero_id = :id ORDER BY q.numero
                """, Db.p("id", id));
    }

    private Set<UUID> aulasDestino(UUID id) {
        return db.list("SELECT aula_id AS a FROM matadero_aula WHERE matadero_id = :id", Db.p("id", id)).stream()
                .map(r -> (UUID) r.get("a")).collect(Collectors.toSet());
    }

    public Map<String, Object> detalle(UUID id) {
        Map<String, Object> matadero = cabecera(id, false);
        boolean manage = gestiona();
        boolean closed = "CERRADO".equals(matadero.get("estado"));
        var questions = preguntas(id);
        if (!manage) questions.forEach(q -> q.remove("correcta"));
        var p = alcance();
        p.put("id", id);
        var students = db.list("""
                SELECT s.id AS "alumnoId", s.dni, s.nombres, s.apellidos, a.nombre AS aula, s.aula_id AS "aulaId",
                       h.respuestas, coalesce(h.version, 0) AS version, v.nota
                  FROM alumno s JOIN aula a ON a.id = s.aula_id
                  LEFT JOIN hoja_respuesta h ON h.alumno_id = s.id AND h.matadero_id = :id
                  LEFT JOIN v_nota v ON v.alumno_id = s.id AND v.matadero_id = :id
                 WHERE (:todas OR s.aula_id IN (:aulas))
                   AND (h.alumno_id IS NOT NULL OR (s.estado = 'ACTIVA'
                        AND (NOT EXISTS (SELECT 1 FROM matadero_aula x WHERE x.matadero_id = :id)
                             OR s.aula_id IN (SELECT aula_id FROM matadero_aula WHERE matadero_id = :id))))
                 ORDER BY a.nombre, s.apellidos, s.nombres
                """, p);
        if (!manage && !closed) students.forEach(s -> s.put("nota", null));
        matadero.put("preguntas", questions);
        matadero.put("aulaIds", aulasDestino(id));
        matadero.put("alumnos", students);
        matadero.put("verClave", manage);
        matadero.put("verNotas", manage || closed);
        matadero.put("puedeEditarRespuestas", Actual.usuario().puede(Permiso.MATADERO_RESPUESTAS) && (manage || !closed));
        return matadero;
    }

    // ---------- Creación y edición ----------

    @Transactional
    public UUID guardar(UUID id, Datos d) {
        if (d.fecha() == null) throw ApiException.bad("Indica la fecha del matadero");
        reloj.razonable(d.fecha(), "La fecha del matadero no es válida");
        List<Pregunta> questions = d.preguntas() == null ? List.of() : d.preguntas();
        if (questions.isEmpty()) throw ApiException.bad("Agrega al menos una pregunta");
        if (questions.size() > MAX_PREGUNTAS) throw ApiException.bad("El máximo es de " + MAX_PREGUNTAS + " preguntas");
        List<Map<String, Object>> clean = new ArrayList<>();
        Set<String> courses = new LinkedHashSet<>();
        for (int i = 0; i < questions.size(); i++) {
            Pregunta q = questions.get(i);
            String n = "Pregunta " + (i + 1) + ": ";
            if (q.cursoId() == null) throw ApiException.bad(n + "elige el curso");
            courses.add((String) db.require("SELECT nombre FROM curso WHERE id = :id", Db.p("id", q.cursoId()),
                    n + "curso no encontrado").get("nombre"));
            String key = q.correcta() == null ? "" : q.correcta().trim().toUpperCase();
            if (!key.matches("[A-E]")) throw ApiException.bad(n + "marca la alternativa correcta (A–E)");
            BigDecimal points = puntaje(q.puntos(), n + "indica el puntaje");
            BigDecimal penalty = puntaje(q.penalidad() == null ? BigDecimal.ZERO : q.penalidad(), n + "penalidad no válida");
            String statement = Texto.limpio(q.enunciado());
            if (statement != null && statement.length() > 1000) throw ApiException.bad(n + "el enunciado es demasiado largo");
            clean.add(Db.p("numero", i + 1, "curso", q.cursoId(), "enunciado", statement, "correcta", key,
                    "puntos", points, "penalidad", penalty));
        }
        String title = Texto.limpio(d.titulo());
        if (title == null) title = "Matadero " + d.fecha().format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) + " · "
                + String.join(", ", courses);
        if (title.length() > 160) title = title.substring(0, 159) + "…";
        Set<UUID> rooms = new LinkedHashSet<>(d.aulaIds() == null ? List.<UUID>of() : d.aulaIds());
        rooms.forEach(a -> db.require("SELECT id FROM aula WHERE id = :id", Db.p("id", a), "Aula no encontrada"));

        Map<String, Object> before = null;
        if (id == null) {
            id = UUID.randomUUID();
            db.run("INSERT INTO matadero (id, fecha, titulo, estado, creado_por) VALUES (:id, :fecha, :titulo, 'ABIERTO', :user)",
                    Db.p("id", id, "fecha", d.fecha(), "titulo", title, "user", Actual.usuario().id()));
        } else {
            cabecera(id, true);
            before = foto(id);
            long sheets = db.count("SELECT count(*) FROM hoja_respuesta WHERE matadero_id = :id", Db.p("id", id));
            if (sheets > 0 && clean.size() != ((List<?>) before.get("preguntas")).size())
                throw ApiException.conflict("Ya hay respuestas registradas: no se puede cambiar la cantidad de preguntas. "
                        + "Sí puedes corregir la clave, los puntos, la penalidad, el curso y el enunciado.");
            db.run("UPDATE matadero SET fecha = :fecha, titulo = :titulo WHERE id = :id",
                    Db.p("id", id, "fecha", d.fecha(), "titulo", title));
            db.run("DELETE FROM pregunta WHERE matadero_id = :id", Db.p("id", id));
            db.run("DELETE FROM matadero_aula WHERE matadero_id = :id", Db.p("id", id));
        }
        for (Map<String, Object> q : clean) {
            q.put("id", id);
            db.run("""
                    INSERT INTO pregunta (matadero_id, numero, curso_id, enunciado, correcta, puntos, penalidad)
                    VALUES (:id, :numero, :curso, :enunciado, :correcta, :puntos, :penalidad)
                    """, q);
        }
        for (UUID room : rooms) {
            db.run("INSERT INTO matadero_aula (matadero_id, aula_id) VALUES (:m, :a)", Db.p("m", id, "a", room));
        }
        Map<String, Object> after = foto(id);
        String description = (before == null ? "Creó " : "Editó ") + title;
        if (before != null && !Objects.equals(claveDe(before), claveDe(after)))
            description += " (cambió la clave o los puntajes: las notas se recalcularon)";
        bitacora.registrar(before == null ? "CREAR" : "EDITAR", "matadero", id, description, before, after);
        return id;
    }

    private static String claveDe(Map<String, Object> foto) {
        return ((List<?>) foto.get("preguntas")).stream().map(o -> {
            Map<?, ?> q = (Map<?, ?>) o;
            return q.get("correcta") + "/" + ((BigDecimal) q.get("puntos")).stripTrailingZeros() + "/"
                    + ((BigDecimal) q.get("penalidad")).stripTrailingZeros();
        }).collect(Collectors.joining(","));
    }

    private static BigDecimal puntaje(BigDecimal value, String message) {
        if (value == null || value.signum() < 0 || value.compareTo(MAX_PUNTOS) > 0
                || value.stripTrailingZeros().scale() > 2)
            throw ApiException.bad(message + " (de 0 a 1000, con hasta 2 decimales)");
        return value;
    }

    private Map<String, Object> foto(UUID id) {
        Map<String, Object> row = db.require("SELECT fecha, titulo, estado FROM matadero WHERE id = :id", Db.p("id", id),
                "Matadero no encontrado");
        row.put("preguntas", preguntas(id));
        row.put("aulas", db.list("""
                SELECT a.nombre FROM matadero_aula x JOIN aula a ON a.id = x.aula_id WHERE x.matadero_id = :id ORDER BY a.nombre
                """, Db.p("id", id)).stream().map(r -> r.get("nombre")).toList());
        return row;
    }

    @Transactional
    public void cambiarEstado(UUID id, String estado) {
        if (!"ABIERTO".equals(estado) && !"CERRADO".equals(estado)) throw ApiException.bad("Estado no válido");
        Map<String, Object> m = cabecera(id, true);
        if (estado.equals(m.get("estado"))) return;
        db.run("UPDATE matadero SET estado = :estado WHERE id = :id", Db.p("estado", estado, "id", id));
        bitacora.registrar("EDITAR", "matadero", id, ("CERRADO".equals(estado) ? "Cerró " : "Reabrió ") + m.get("titulo"));
    }

    @Transactional
    public void eliminar(UUID id) {
        Map<String, Object> m = cabecera(id, true);
        Map<String, Object> before = foto(id);
        // La bitácora conserva las respuestas y notas que se eliminan.
        before.put("respuestas", db.list("""
                SELECT s.dni, h.respuestas, v.nota FROM hoja_respuesta h JOIN alumno s ON s.id = h.alumno_id
                  JOIN v_nota v ON v.matadero_id = h.matadero_id AND v.alumno_id = h.alumno_id
                 WHERE h.matadero_id = :id ORDER BY s.dni
                """, Db.p("id", id)));
        db.run("DELETE FROM matadero WHERE id = :id", Db.p("id", id));
        bitacora.registrar("ELIMINAR", "matadero", id, "Eliminó " + m.get("titulo"), before, null);
    }

    // ---------- Respuestas ----------

    private BigDecimal nota(UUID matadero, UUID alumno) {
        return db.one("SELECT nota FROM v_nota WHERE matadero_id = :m AND alumno_id = :a", Db.p("m", matadero, "a", alumno))
                .map(r -> (BigDecimal) r.get("nota")).orElse(null);
    }

    /** Guarda todo o nada. respuestas nula o vacía elimina la hoja del alumno. */
    @Transactional
    public List<Map<String, Object>> guardarHojas(UUID id, Guardar d) {
        Map<String, Object> m = cabecera(id, true);
        UsuarioActual user = Actual.usuario();
        boolean manage = gestiona();
        boolean closed = "CERRADO".equals(m.get("estado"));
        if (closed && !manage) throw ApiException.forbidden("El matadero está cerrado: solo el director puede cambiar respuestas");
        if (d.hojas() == null || d.hojas().isEmpty()) return List.of();
        if (d.hojas().size() > 2000) throw ApiException.bad("Demasiadas hojas en un solo envío");
        boolean imported = "IMPORTACION".equals(d.origen());
        int total = preguntas(id).size();
        Set<UUID> rooms = aulasDestino(id);
        Set<UUID> seen = new HashSet<>();
        List<Map<String, Object>> out = new ArrayList<>();
        int changed = 0;
        for (Hoja hoja : d.hojas()) {
            if (hoja.alumnoId() == null || !seen.add(hoja.alumnoId())) throw ApiException.bad("Hay alumnos repetidos o sin identificar");
            Map<String, Object> s = db.require("SELECT dni, nombres, apellidos, aula_id AS aula FROM alumno WHERE id = :id",
                    Db.p("id", hoja.alumnoId()), "Alumno no encontrado");
            String who = s.get("apellidos") + ", " + s.get("nombres");
            if (!user.veAula((UUID) s.get("aula"))) throw ApiException.forbidden(who + " no es de tus aulas");
            var p = Db.p("m", id, "a", hoja.alumnoId(), "user", user.id());
            Map<String, Object> current = db.one(
                    "SELECT respuestas, version FROM hoja_respuesta WHERE matadero_id = :m AND alumno_id = :a FOR UPDATE", p)
                    .orElse(null);
            if (current == null && !rooms.isEmpty() && !rooms.contains((UUID) s.get("aula")))
                throw ApiException.bad(who + " no pertenece a las aulas de este matadero");
            String answers = normalizar(hoja.respuestas(), total, who);
            String previous = current == null ? null : (String) current.get("respuestas");
            int version = current == null ? 0 : ((Number) current.get("version")).intValue();
            if (!Objects.equals(previous, answers)) {
                if (hoja.version() == null || hoja.version() != version)
                    throw ApiException.conflict("Otra persona cambió las respuestas de " + who + ". Revisa esa fila antes de volver a guardar.");
                BigDecimal scoreBefore = nota(id, hoja.alumnoId());
                p.put("respuestas", answers);
                if (answers == null) {
                    db.run("DELETE FROM hoja_respuesta WHERE matadero_id = :m AND alumno_id = :a", p);
                    version = 0;
                } else if (current == null) {
                    db.run("""
                            INSERT INTO hoja_respuesta (matadero_id, alumno_id, respuestas, actualizado_por)
                            VALUES (:m, :a, :respuestas, :user)
                            """, p);
                    version = 1;
                } else {
                    db.run("""
                            UPDATE hoja_respuesta SET respuestas = :respuestas, version = version + 1,
                                   actualizado_por = :user, actualizado_en = now() WHERE matadero_id = :m AND alumno_id = :a
                            """, p);
                    version++;
                }
                BigDecimal scoreAfter = nota(id, hoja.alumnoId());
                String action = imported ? "IMPORTAR" : previous == null ? "CREAR" : answers == null ? "ELIMINAR" : "EDITAR";
                bitacora.registrar(action, "respuestas", id + "/" + hoja.alumnoId(),
                        m.get("titulo") + ": " + who + " " + (previous == null ? "(sin hoja)" : previous) + " → "
                                + (answers == null ? "(sin hoja)" : answers) + " · nota " + texto(scoreBefore) + " → "
                                + texto(scoreAfter) + (closed ? " · matadero cerrado" : ""),
                        Db.p("dni", s.get("dni"), "respuestas", previous, "nota", scoreBefore),
                        Db.p("dni", s.get("dni"), "respuestas", answers, "nota", scoreAfter));
                changed++;
            }
            out.add(Db.p("alumnoId", hoja.alumnoId(), "respuestas", answers, "version", version,
                    "nota", manage || closed ? nota(id, hoja.alumnoId()) : null));
        }
        if (imported)
            bitacora.registrar("IMPORTAR", "matadero", id,
                    m.get("titulo") + ": importación de " + d.hojas().size() + " hojas, " + changed + " con cambios");
        return out;
    }

    private static String texto(BigDecimal score) {
        return score == null ? "—" : score.stripTrailingZeros().toPlainString();
    }

    private static String normalizar(String value, int total, String who) {
        if (value == null || value.isEmpty()) return null;
        String answers = value.toUpperCase();
        if (answers.length() != total || !answers.matches("[A-E-]+"))
            throw ApiException.bad("Respuestas no válidas para " + who + ": se esperan " + total + " alternativas (A–E o vacío)");
        return answers.chars().allMatch(c -> c == '-') ? null : answers;
    }

    // ---------- Importación ----------

    private static final Set<String> CABECERA_ID = Set.of("dni", "dni o nombre", "dni nombre", "alumno", "nombre", "nombres",
            "estudiante", "apellidos y nombres", "nombre completo");

    /** Revisa una tabla (primera columna DNI o nombre; luego una columna por pregunta). No guarda nada. */
    public Map<String, Object> revisar(UUID id, List<List<String>> table) {
        Map<String, Object> m = cabecera(id, false);
        if ("CERRADO".equals(m.get("estado")) && !gestiona()) throw ApiException.forbidden("El matadero está cerrado");
        if (table == null || table.isEmpty()) throw ApiException.bad("No hay filas para importar");
        if (table.size() > 5001) throw ApiException.bad("El máximo es de 5000 filas");
        UsuarioActual user = Actual.usuario();
        int total = preguntas(id).size();
        Set<UUID> rooms = aulasDestino(id);

        boolean header = CABECERA_ID.contains(Texto.clave(celda(table.getFirst(), 0)));
        List<List<String>> data = header ? table.subList(1, table.size()) : table;
        int start = 1;
        if (header) {
            if (CABECERA_ID.contains(Texto.clave(celda(table.getFirst(), 1)))) start = 2;
        } else {
            List<String> second = data.stream().map(r -> celda(r, 1)).filter(c -> !c.isEmpty()).toList();
            if (!second.isEmpty() && second.stream().allMatch(c -> c.length() > 1)) start = 2;
        }

        Map<String, Map<String, Object>> byDni = new HashMap<>();
        Map<String, List<Map<String, Object>>> byName = new HashMap<>();
        for (Map<String, Object> s : db.list("""
                SELECT s.id, s.dni, s.nombres, s.apellidos, s.estado, s.aula_id AS "aulaId", a.nombre AS aula,
                       h.respuestas, coalesce(h.version, 0) AS version
                  FROM alumno s JOIN aula a ON a.id = s.aula_id
                  LEFT JOIN hoja_respuesta h ON h.alumno_id = s.id AND h.matadero_id = :id
                """, Db.p("id", id))) {
            byDni.put((String) s.get("dni"), s);
            // Entre homónimos de distintas aulas solo cuentan los que pueden rendir este matadero.
            boolean eligible = user.veAula((UUID) s.get("aulaId"))
                    && (s.get("respuestas") != null || rooms.isEmpty() || rooms.contains((UUID) s.get("aulaId")));
            if (!eligible) continue;
            String first = Texto.clave(s.get("apellidos") + " " + s.get("nombres"));
            String second = Texto.clave(s.get("nombres") + " " + s.get("apellidos"));
            byName.computeIfAbsent(first, k -> new ArrayList<>()).add(s);
            if (!second.equals(first)) byName.computeIfAbsent(second, k -> new ArrayList<>()).add(s);
        }

        List<Map<String, Object>> rows = new ArrayList<>();
        Map<Object, List<Map<String, Object>>> repeated = new HashMap<>();
        for (int index = 0; index < data.size(); index++) {
            List<String> raw = data.get(index);
            String identifier = celda(raw, 0);
            List<String> errors = new ArrayList<>();
            Map<String, Object> student = null;
            String documento = identifier.replaceAll("\\s", "").toUpperCase(Locale.ROOT);
            student = byDni.get(documento);
            if (identifier.isEmpty()) {
                errors.add("Falta el DNI o nombre");
            } else if (documento.matches("\\d+")) {
                // Excel quita los ceros iniciales cuando la celda es numérica (DNI de 8 cifras, CE de 9).
                Set<Map<String, Object>> posibles = Collections.newSetFromMap(new IdentityHashMap<>());
                if (student != null) posibles.add(student);
                if (documento.length() < 8 || student == null)
                    for (int cifras = 8; cifras <= 9; cifras++)
                        if (documento.length() >= 6 && documento.length() < cifras && byDni.containsKey("0".repeat(cifras - documento.length()) + documento))
                            posibles.add(byDni.get("0".repeat(cifras - documento.length()) + documento));
                student = posibles.size() == 1 ? posibles.iterator().next() : null;
                if (posibles.size() > 1) errors.add("Varios alumnos tienen un documento parecido; escribe todos sus dígitos, con los ceros");
                else if (student == null) errors.add(documento.length() < 6 ? "El documento está incompleto" : "No hay un alumno con ese documento");
                identifier = student == null ? documento : (String) student.get("dni");
            } else if (student == null) {
                List<Map<String, Object>> matches = byName.getOrDefault(Texto.clave(identifier), List.of());
                if (matches.size() == 1) student = matches.getFirst();
                else if (matches.isEmpty()) errors.add("No se encontró ese nombre completo; usa el documento");
                else errors.add("Hay " + matches.size() + " alumnos con ese nombre; usa el documento");
            }
            if (student != null) {
                if (!user.veAula((UUID) student.get("aulaId"))) {
                    errors.add("Ese alumno no es de tus aulas");
                    student = null;
                } else if (student.get("respuestas") == null && !rooms.isEmpty() && !rooms.contains((UUID) student.get("aulaId"))) {
                    errors.add("El alumno no pertenece a las aulas de este matadero");
                }
            }
            List<String> answers = new ArrayList<>();
            boolean any = false;
            for (int q = 0; q < total; q++) {
                String cell = celda(raw, start + q).toUpperCase();
                if (cell.isEmpty() || cell.equals("-") || cell.equals("_") || cell.equals(".")) {
                    answers.add("");
                } else {
                    answers.add(cell);
                    any = true;
                    if (!cell.matches("[A-E]")) errors.add("P" + (q + 1) + ": «" + cell + "» no es una alternativa (A–E o vacío)");
                }
            }
            if (IntStream.range(start + total, raw.size()).anyMatch(i -> !celda(raw, i).isEmpty()))
                errors.add("La fila tiene más respuestas que las " + total + " preguntas del matadero");
            // Una fila sin respuestas (alumno que no rindió en la plantilla) se omite.
            boolean skip = !any && errors.isEmpty();
            Map<String, Object> row = Db.p("fila", index + (header ? 2 : 1), "identificador", identifier,
                    "alumnoId", student == null ? null : student.get("id"),
                    "alumno", student == null ? null : student.get("apellidos") + ", " + student.get("nombres"),
                    "aula", student == null ? null : student.get("aula"),
                    "respuestas", answers, "errores", errors, "omitir", skip,
                    "anterior", student == null ? null : student.get("respuestas"),
                    "version", student == null ? 0 : student.get("version"));
            rows.add(row);
            if (student != null && !skip) repeated.computeIfAbsent(student.get("id"), k -> new ArrayList<>()).add(row);
        }
        repeated.values().stream().filter(list -> list.size() > 1).forEach(list -> list.forEach(row -> {
            @SuppressWarnings("unchecked") List<String> errors = (List<String>) row.get("errores");
            errors.add("El alumno aparece en más de una fila");
        }));
        return Map.of("preguntas", total, "filas", rows);
    }

    private static String celda(List<String> row, int index) {
        if (index >= row.size() || row.get(index) == null) return "";
        return row.get(index).trim();
    }

    /** Plantilla con los alumnos ya cargados: solo hay que escribir las alternativas. */
    public byte[] plantilla(UUID id) {
        Map<String, Object> detail = detalle(id);
        @SuppressWarnings("unchecked") List<Map<String, Object>> students = (List<Map<String, Object>>) detail.get("alumnos");
        int total = ((List<?>) detail.get("preguntas")).size();
        List<String> titles = new ArrayList<>(List.of("DNI", "Alumno"));
        IntStream.rangeClosed(1, total).forEach(i -> titles.add("P" + i));
        List<List<Object>> rows = new ArrayList<>();
        for (Map<String, Object> s : students) {
            List<Object> row = new ArrayList<>(List.of(s.get("dni"), s.get("apellidos") + ", " + s.get("nombres")));
            String answers = (String) s.get("respuestas");
            for (int i = 0; i < total; i++)
                row.add(answers == null || i >= answers.length() || answers.charAt(i) == '-' ? "" : answers.substring(i, i + 1));
            rows.add(row);
        }
        Excel.Libro book = new Excel.Libro().hoja("Respuestas", titles, rows).columnaTexto(0, 0).ancho(0, 1, 40);
        book.opciones(0, 1, Math.max(1, rows.size() + 50), 2, 1 + total, "A", "B", "C", "D", "E");
        return book.bytes();
    }

    // ---------- Resultados ----------

    public Map<String, Object> resultados(LocalDate desde, LocalDate hasta, UUID aulaId) {
        UsuarioActual user = Actual.usuario();
        if (aulaId != null && !user.veAula(aulaId)) throw ApiException.forbidden("Esa aula no está asignada a tu usuario");
        LocalDate to = hasta == null ? reloj.hoy() : hasta;
        LocalDate from = desde == null ? to.minusDays(30) : desde;
        var p = alcance();
        p.putAll(Db.p("desde", from, "hasta", to, "soloCerrados", !gestiona(),
                "sinAula", aulaId == null, "aula", aulaId == null ? new UUID(0, 0) : aulaId));
        var exams = db.list("""
                SELECT m.id, m.fecha, m.titulo, (SELECT sum(puntos) FROM pregunta q WHERE q.matadero_id = m.id) AS maximo
                  FROM matadero m
                 WHERE m.fecha BETWEEN :desde AND :hasta AND (NOT :soloCerrados OR m.estado = 'CERRADO') AND
                """ + VISIBLE + " ORDER BY m.fecha, m.creado_en", p);
        var scores = db.list("""
                SELECT s.id AS "alumnoId", s.dni, s.nombres, s.apellidos, a.nombre AS aula, v.matadero_id AS m, v.nota
                  FROM v_nota v JOIN matadero m ON m.id = v.matadero_id JOIN alumno s ON s.id = v.alumno_id
                  JOIN aula a ON a.id = s.aula_id
                 WHERE m.fecha BETWEEN :desde AND :hasta AND (NOT :soloCerrados OR m.estado = 'CERRADO')
                   AND (:todas OR s.aula_id IN (:aulas)) AND (:sinAula OR s.aula_id = :aula)
                 ORDER BY a.nombre, s.apellidos, s.nombres
                """, p);
        // Cuántos mataderos le tocaban a cada alumno en el rango, para el marcador «no rindió X de Y».
        // Incluye a quien no rindió ninguno: así también aparece en la tabla.
        var expected = db.list("""
                SELECT s.id AS "alumnoId", s.dni, s.nombres, s.apellidos, a.nombre AS aula, count(m.id) AS esperados
                  FROM alumno s JOIN aula a ON a.id = s.aula_id
                  JOIN matadero m ON m.fecha BETWEEN :desde AND :hasta AND (NOT :soloCerrados OR m.estado = 'CERRADO')
                 WHERE (:todas OR s.aula_id IN (:aulas)) AND (:sinAula OR s.aula_id = :aula) AND
                """ + LE_TOCABA + """
                 GROUP BY s.id, s.dni, s.nombres, s.apellidos, a.nombre
                 ORDER BY a.nombre, s.apellidos, s.nombres
                """, p);
        Map<Object, BigDecimal> max = new HashMap<>();
        exams.forEach(e -> max.put(e.get("id"), (BigDecimal) e.get("maximo")));
        Map<Object, Map<String, Object>> students = new LinkedHashMap<>();
        for (Map<String, Object> r : scores) {
            Map<String, Object> s = students.computeIfAbsent(r.get("alumnoId"), k -> Db.p("alumnoId", k, "dni", r.get("dni"),
                    "nombres", r.get("nombres"), "apellidos", r.get("apellidos"), "aula", r.get("aula"),
                    "notas", new HashMap<String, Object>(), "total", BigDecimal.ZERO, "maximo", BigDecimal.ZERO, "rendidos", 0));
            @SuppressWarnings("unchecked") Map<String, Object> notes = (Map<String, Object>) s.get("notas");
            notes.put(r.get("m").toString(), r.get("nota"));
            s.put("total", ((BigDecimal) s.get("total")).add((BigDecimal) r.get("nota")));
            s.put("maximo", ((BigDecimal) s.get("maximo")).add(max.getOrDefault(r.get("m"), BigDecimal.ZERO)));
            s.put("rendidos", (Integer) s.get("rendidos") + 1);
        }
        for (Map<String, Object> r : expected) {
            Map<String, Object> s = students.computeIfAbsent(r.get("alumnoId"), k -> Db.p("alumnoId", k, "dni", r.get("dni"),
                    "nombres", r.get("nombres"), "apellidos", r.get("apellidos"), "aula", r.get("aula"),
                    "notas", new HashMap<String, Object>(), "total", BigDecimal.ZERO, "maximo", BigDecimal.ZERO, "rendidos", 0));
            s.put("esperados", ((Number) r.get("esperados")).intValue());
        }
        for (Map<String, Object> s : students.values()) {
            int esperados = Math.max((Integer) s.getOrDefault("esperados", 0), (Integer) s.get("rendidos"));
            s.put("esperados", esperados);
            s.put("noRendidos", esperados - (Integer) s.get("rendidos"));
        }
        return Map.of("desde", from, "hasta", to, "mataderos", exams, "alumnos", students.values());
    }
}
