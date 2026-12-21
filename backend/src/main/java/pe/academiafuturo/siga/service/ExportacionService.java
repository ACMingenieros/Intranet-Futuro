package pe.academiafuturo.siga.service;

import java.time.LocalDate;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.academiafuturo.siga.common.*;
import pe.academiafuturo.siga.security.Actual;
import pe.academiafuturo.siga.security.Permiso;

@Service
public class ExportacionService {
    private final Db db;
    private final Reloj reloj;
    private final Auditoria bitacora;
    private final AsistenciaService asistencia;
    private final MataderoService mataderos;

    public ExportacionService(Db db, Reloj reloj, Auditoria bitacora, AsistenciaService asistencia, MataderoService mataderos) {
        this.db = db;
        this.reloj = reloj;
        this.bitacora = bitacora;
        this.asistencia = asistencia;
        this.mataderos = mataderos;
    }

    public record Archivo(String nombre, byte[] contenido) {
    }

    // Consultas completas. Nunca incluyen contraseñas ni tokens.
    private static final String ALUMNOS = """
            SELECT s.dni AS "DNI", s.tipo_documento AS "Tipo de documento", s.apellidos AS "Apellidos",
                   s.nombres AS "Nombres", s.carrera AS "Carrera",
                   s.condicion AS "Condición", a.nombre AS "Aula", s.telefono AS "Teléfono", s.estado AS "Estado",
                   s.fecha_alta AS "Fecha de alta", s.mensualidad AS "Mensualidad", s.dia_pago AS "Día de pago",
                   s.cobro_desde AS "Cobrar desde", s.retirado_en AS "Retirado el"
              FROM alumno s JOIN aula a ON a.id = s.aula_id
             WHERE (:todas OR s.aula_id IN (:aulas)) ORDER BY a.nombre, s.apellidos, s.nombres
            """;
    private static final String APODERADOS = """
            SELECT f.dni AS "DNI", f.apellidos AS "Apellidos", f.nombres AS "Nombres", f.telefono AS "Teléfono",
                   f.parentesco AS "Parentesco", s.dni AS "DNI alumno", s.apellidos || ', ' || s.nombres AS "Alumno"
              FROM familiar f LEFT JOIN familiar_alumno fa ON fa.familiar_id = f.id
              LEFT JOIN alumno s ON s.id = fa.alumno_id ORDER BY f.apellidos, f.nombres
            """;
    private static final String MARCAS = """
            SELECT m.fecha AS "Fecha", m.hora AS "Hora", s.dni AS "DNI", s.apellidos AS "Apellidos", s.nombres AS "Nombres",
                   a.nombre AS "Aula", m.estado AS "Estado", m.origen AS "Origen", u.nombre AS "Registrado por"
              FROM marca m JOIN alumno s ON s.id = m.alumno_id JOIN aula a ON a.id = m.aula_id
              LEFT JOIN usuario u ON u.id = m.registrado_por
             WHERE (:todas OR m.aula_id IN (:aulas)) AND m.fecha BETWEEN :desde AND :hasta
             ORDER BY m.fecha, a.nombre, s.apellidos
            """;
    private static final String PREGUNTAS = """
            SELECT m.fecha AS "Fecha", m.titulo AS "Matadero", q.numero AS "N°", c.nombre AS "Curso",
                   q.enunciado AS "Enunciado", q.correcta AS "Correcta", q.puntos AS "Puntos", q.penalidad AS "Penalidad"
              FROM pregunta q JOIN matadero m ON m.id = q.matadero_id JOIN curso c ON c.id = q.curso_id
             ORDER BY m.fecha, m.creado_en, q.numero
            """;
    private static final String RESPUESTAS = """
            SELECT m.fecha AS "Fecha", m.titulo AS "Matadero", s.dni AS "DNI", s.apellidos AS "Apellidos",
                   s.nombres AS "Nombres", h.respuestas AS "Alternativas", v.nota AS "Nota", u.nombre AS "Último cambio por",
                   h.actualizado_en AS "Último cambio"
              FROM hoja_respuesta h JOIN matadero m ON m.id = h.matadero_id JOIN alumno s ON s.id = h.alumno_id
              JOIN v_nota v ON v.matadero_id = h.matadero_id AND v.alumno_id = h.alumno_id
              LEFT JOIN usuario u ON u.id = h.actualizado_por ORDER BY m.fecha, m.titulo, s.apellidos
            """;
    private static final String CARGOS = """
            SELECT s.dni AS "DNI", s.apellidos AS "Apellidos", s.nombres AS "Nombres", a.nombre AS "Aula",
                   c.concepto AS "Concepto", c.vence AS "Vence", c.monto AS "Monto", c.pagado AS "Pagado",
                   CASE WHEN c.anulado THEN 0 ELSE c.monto - c.pagado END AS "Saldo",
                   CASE WHEN c.anulado THEN 'ANULADO' WHEN c.pagado >= c.monto THEN 'PAGADO'
                        WHEN c.vence < :hoy THEN 'VENCIDO' WHEN c.pagado > 0 THEN 'PARCIAL' ELSE 'PENDIENTE' END AS "Estado",
                   c.motivo_anulacion AS "Motivo de anulación"
              FROM v_cargo c JOIN alumno s ON s.id = c.alumno_id JOIN aula a ON a.id = s.aula_id
             ORDER BY c.vence, s.apellidos
            """;
    private static final String PAGOS = """
            SELECT p.fecha AS "Fecha", s.dni AS "DNI", s.apellidos AS "Apellidos", s.nombres AS "Nombres",
                   c.concepto AS "Concepto", p.monto AS "Monto", p.medio AS "Medio", p.referencia AS "Referencia",
                   u.nombre AS "Registrado por", p.creado_en AS "Registrado el", p.anulado_en AS "Anulado el",
                   x.nombre AS "Anulado por", p.motivo_anulacion AS "Motivo de anulación"
              FROM pago p JOIN cargo c ON c.id = p.cargo_id JOIN alumno s ON s.id = c.alumno_id
              LEFT JOIN usuario u ON u.id = p.registrado_por LEFT JOIN usuario x ON x.id = p.anulado_por
             ORDER BY p.fecha, p.creado_en
            """;
    private static final String BITACORA = """
            SELECT fecha AS "Fecha y hora", usuario AS "Usuario", rol AS "Rol", accion AS "Acción", entidad AS "Módulo",
                   descripcion AS "Descripción", CAST(antes AS text) AS "Antes", CAST(despues AS text) AS "Después", ip AS "IP"
              FROM bitacora ORDER BY id DESC LIMIT 200000
            """;

    @Transactional
    public Archivo exportar(String modulo, LocalDate desde, LocalDate hasta, UUID aulaId) {
        var user = Actual.usuario();
        Permiso needed = switch (modulo) {
            case "alumnos" -> Permiso.REPORTES;
            case "apoderados" -> Permiso.APODERADOS;
            case "asistencia" -> Permiso.ASISTENCIA_VER;
            case "resultados" -> Permiso.MATADERO_VER;
            case "pagos" -> Permiso.PAGOS_VER;
            case "bitacora" -> Permiso.BITACORA;
            case "todo" -> Permiso.EXPORTAR_TODO;
            default -> throw ApiException.notFound("No existe esa exportación");
        };
        if (!user.puede(needed)) throw ApiException.forbidden("Tu usuario no puede exportar este módulo");
        Excel.Libro book = Excel.Libro.grande();
        var today = Db.p("hoy", reloj.hoy());
        switch (modulo) {
            case "alumnos" -> {
                // Igual que en pantalla: solo sus aulas, y los montos solo para quien los puede ver.
                boolean cobro = user.puede(Permiso.PAGOS_VER) || user.puede(Permiso.ALUMNOS_GESTIONAR);
                book.hoja("Alumnos", fila -> db.cada(ALUMNOS,
                        Db.p("todas", user.todasLasAulas(), "aulas", Db.ids(user.aulas())), row -> {
                            if (!cobro) row.keySet().removeAll(List.of("Mensualidad", "Día de pago", "Cobrar desde"));
                            fila.accept(row);
                        }));
            }
            case "apoderados" -> book.hoja("Apoderados", fila -> db.cada(APODERADOS, Map.of(), fila));
            case "asistencia" -> {
                LocalDate to = hasta == null ? reloj.hoy() : hasta;
                LocalDate from = desde == null ? to.withDayOfMonth(1) : desde;
                if (aulaId != null && !user.veAula(aulaId)) throw ApiException.forbidden("Esa aula no es tuya");
                book.hoja("Resumen", resumen(from, to, aulaId));
                var alcance = Db.p("todas", user.todasLasAulas() && aulaId == null,
                        "aulas", Db.ids(aulaId != null ? List.of(aulaId) : user.aulas()), "desde", from, "hasta", to);
                book.hoja("Marcas", fila -> db.cada(MARCAS, alcance, fila));
            }
            case "resultados" -> resultados(book, desde, hasta, aulaId);
            case "pagos" -> {
                book.hoja("Cargos", fila -> db.cada(CARGOS, today, fila));
                book.hoja("Pagos", fila -> db.cada(PAGOS, Map.of(), fila));
            }
            case "bitacora" -> book.hoja("Bitácora", fila -> db.cada(BITACORA, Map.of(), fila));
            default -> todo(book, today);
        }
        // El libro se termina antes de anotar: mientras una anotación está abierta, las demás esperan su turno.
        byte[] contenido = book.bytes();
        bitacora.registrar("EXPORTAR", modulo.equals("todo") ? "sistema" : modulo, null,
                modulo.equals("todo") ? "Exportó todos los datos del sistema" : "Exportó " + modulo);
        return new Archivo("futuro-" + modulo + "-" + reloj.hoy() + ".xlsx", contenido);
    }

    private void todo(Excel.Libro book, Map<String, Object> today) {
        book.hoja("Alumnos", fila -> db.cada(ALUMNOS, Db.p("todas", true, "aulas", Db.ids(null)), fila));
        book.hoja("Apoderados", fila -> db.cada(APODERADOS, Map.of(), fila));
        book.hoja("Ciclos", db.list("""
                SELECT nombre AS "Ciclo", inicio AS "Inicio", fin AS "Fin", activo AS "Activo" FROM ciclo_academico ORDER BY inicio
                """));
        book.hoja("Aulas", db.list("""
                SELECT a.nombre AS "Aula", c.nombre AS "Ciclo", a.hora_entrada AS "Hora de entrada",
                       a.tolerancia_min AS "Tolerancia (min)", a.activa AS "Activa"
                  FROM aula a LEFT JOIN ciclo_academico c ON c.id = a.ciclo_id ORDER BY a.nombre
                """));
        book.hoja("Usuarios", db.list("""
                SELECT u.login AS "Usuario", u.nombre AS "Nombre", coalesce(r.nombre, 'Alumno') AS "Rol", u.activo AS "Activo",
                       (SELECT string_agg(a.nombre, ', ' ORDER BY a.nombre) FROM usuario_aula x JOIN aula a ON a.id = x.aula_id
                         WHERE x.usuario_id = u.id) AS "Aulas asignadas"
                  FROM usuario u LEFT JOIN rol r ON r.id = u.rol_id WHERE u.tipo = 'PERSONAL' ORDER BY u.login
                """));
        var siempre = Db.p("todas", true, "aulas", Db.ids(null),
                "desde", LocalDate.of(2000, 1, 1), "hasta", reloj.hoy().plusYears(1));
        book.hoja("Marcas", fila -> db.cada(MARCAS, siempre, fila));
        book.hoja("Justificaciones", db.list("""
                SELECT j.fecha AS "Fecha", s.dni AS "DNI", s.apellidos AS "Apellidos", s.nombres AS "Nombres",
                       j.motivo AS "Motivo", j.estado AS "Estado", c.nombre AS "Registrada por", r.nombre AS "Resuelta por"
                  FROM justificacion j JOIN alumno s ON s.id = j.alumno_id LEFT JOIN usuario c ON c.id = j.creado_por
                  LEFT JOIN usuario r ON r.id = j.resuelto_por ORDER BY j.fecha
                """));
        book.hoja("Cursos", db.list("""
                SELECT nombre AS "Curso", activo AS "Activo" FROM curso ORDER BY nombre
                """));
        book.hoja("Mataderos", db.list("""
                SELECT m.fecha AS "Fecha", m.titulo AS "Matadero", m.estado AS "Estado", u.nombre AS "Creado por",
                       (SELECT string_agg(a.nombre, ', ' ORDER BY a.nombre) FROM matadero_aula x JOIN aula a ON a.id = x.aula_id
                         WHERE x.matadero_id = m.id) AS "Aulas (vacío = todas)"
                  FROM matadero m LEFT JOIN usuario u ON u.id = m.creado_por ORDER BY m.fecha, m.creado_en
                """));
        book.hoja("Preguntas", fila -> db.cada(PREGUNTAS, Map.of(), fila));
        book.hoja("Respuestas y notas", fila -> db.cada(RESPUESTAS, Map.of(), fila));
        book.hoja("Cargos", fila -> db.cada(CARGOS, today, fila));
        book.hoja("Pagos", fila -> db.cada(PAGOS, Map.of(), fila));
        book.hoja("Ajustes", db.list("""
                SELECT nombre_academia AS "Academia", mensualidad AS "Mensualidad", dia_pago AS "Día de pago",
                       dias_aviso AS "Días de aviso" FROM ajustes
                """));
        book.hoja("Bitácora", fila -> db.cada(BITACORA, Map.of(), fila));
    }

    private List<Map<String, Object>> resumen(LocalDate from, LocalDate to, UUID aulaId) {
        return asistencia.resumen(from, to, aulaId).stream().map(r -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("DNI", r.get("dni"));
            row.put("Apellidos", r.get("apellidos"));
            row.put("Nombres", r.get("nombres"));
            row.put("Aula", r.get("aula"));
            row.put("Asistencias", r.get("asistencias"));
            row.put("Tardanzas", r.get("tardanzas"));
            row.put("Faltas", r.get("faltas"));
            row.put("Justificadas", r.get("justificadas"));
            return row;
        }).toList();
    }

    @SuppressWarnings("unchecked")
    private void resultados(Excel.Libro book, LocalDate desde, LocalDate hasta, UUID aulaId) {
        Map<String, Object> data = mataderos.resultados(desde, hasta, aulaId);
        List<Map<String, Object>> exams = (List<Map<String, Object>>) data.get("mataderos");
        List<String> titles = new ArrayList<>(List.of("DNI", "Apellidos", "Nombres", "Aula"));
        Set<String> used = new HashSet<>();
        for (var exam : exams) {
            String title = exam.get("fecha") + " " + exam.get("titulo");
            String unique = title;
            for (int i = 2; !used.add(unique); i++) unique = title + " (" + i + ")";
            titles.add(unique);
        }
        titles.addAll(List.of("Total", "Máximo rendido", "Rendidos", "Le tocaban", "No rindió"));
        List<List<Object>> rows = new ArrayList<>();
        for (Map<String, Object> s : (Collection<Map<String, Object>>) data.get("alumnos")) {
            List<Object> row = new ArrayList<>(Arrays.asList(s.get("dni"), s.get("apellidos"), s.get("nombres"), s.get("aula")));
            Map<String, Object> notes = (Map<String, Object>) s.get("notas");
            exams.forEach(e -> row.add(notes.get(e.get("id").toString())));
            row.addAll(Arrays.asList(s.get("total"), s.get("maximo"), s.get("rendidos"), s.get("esperados"), s.get("noRendidos")));
            rows.add(row);
        }
        book.hoja("Resultados", titles, rows);
    }
}
