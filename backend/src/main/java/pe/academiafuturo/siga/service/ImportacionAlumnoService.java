package pe.academiafuturo.siga.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.academiafuturo.siga.common.*;
import pe.academiafuturo.siga.security.Actual;
import pe.academiafuturo.siga.security.Claves;

/** Carga masiva de alumnos: primero se revisa; solo se guarda si no queda ningún error. */
@Service
public class ImportacionAlumnoService {
    private final Db db;
    private final AlumnoService alumnos;
    private final Auditoria bitacora;
    private final Claves claves;

    public ImportacionAlumnoService(Db db, AlumnoService alumnos, Auditoria bitacora, Claves claves) {
        this.db = db;
        this.alumnos = alumnos;
        this.bitacora = bitacora;
        this.claves = claves;
    }

    private static final Map<String, String> COLUMNAS = Map.ofEntries(
            Map.entry("dni", "dni"), Map.entry("documento", "dni"), Map.entry("numero de documento", "dni"),
            Map.entry("tipo de documento", "tipo"), Map.entry("tipo documento", "tipo"), Map.entry("nombres", "nombres"), Map.entry("apellidos", "apellidos"),
            Map.entry("carrera", "carrera"), Map.entry("condicion", "condicion"), Map.entry("aula", "aula"),
            Map.entry("telefono", "telefono"), Map.entry("celular", "telefono"), Map.entry("estado", "estado"),
            Map.entry("mensualidad", "mensualidad"), Map.entry("dia de pago", "dia"), Map.entry("dia pago", "dia"),
            Map.entry("fecha de alta", "alta"), Map.entry("fecha alta", "alta"));

    public byte[] plantilla() {
        List<String> titles = List.of("DNI", "Tipo de documento", "Nombres", "Apellidos", "Carrera", "Condición", "Aula",
                "Teléfono", "Estado", "Mensualidad", "Día de pago", "Fecha de alta");
        Excel.Libro book = new Excel.Libro().hoja("Alumnos", titles, List.of());
        book.columnaTexto(0, 0).columnaTexto(0, 7).ancho(0, 1, 18).ancho(0, 2, 24).ancho(0, 3, 28).ancho(0, 4, 28)
                .ancho(0, 6, 28);
        book.opciones(0, 1, 2000, 1, 1, "DNI", "CE", "Pasaporte");
        book.opciones(0, 1, 2000, 5, 5, db.list("SELECT nombre FROM condicion ORDER BY nombre").stream()
                .map(r -> (String) r.get("nombre")).toArray(String[]::new));
        book.opciones(0, 1, 2000, 8, 8, "Activa", "Pendiente", "Retirada");
        book.hoja("Aulas", List.of("Nombre exacto del aula"),
                db.list("SELECT nombre FROM aula WHERE activa ORDER BY nombre").stream()
                        .map(r -> List.of(r.get("nombre"))).toList());
        book.ancho(1, 0, 40);
        return book.bytes();
    }

    @Transactional
    public Map<String, Object> procesar(List<List<String>> table, boolean confirm) {
        if (table == null || table.size() < 2) throw ApiException.bad("El archivo necesita la fila de títulos y al menos un alumno");
        Map<String, Integer> index = new HashMap<>();
        List<String> header = table.getFirst();
        for (int i = 0; i < header.size(); i++) {
            String key = COLUMNAS.get(Texto.clave(header.get(i)));
            if (key != null) index.putIfAbsent(key, i);
        }
        if (!index.containsKey("dni")) throw ApiException.bad("La primera fila debe tener los títulos; falta la columna DNI");

        Map<String, UUID> rooms = new HashMap<>();
        db.list("SELECT id, nombre FROM aula").forEach(r -> rooms.put(Texto.clave((String) r.get("nombre")), (UUID) r.get("id")));
        Map<String, Integer> times = new HashMap<>();
        table.stream().skip(1).forEach(r -> times.merge(dni(cell(r, index, "dni"), cell(r, index, "tipo")), 1, Integer::sum));

        record Pending(UUID id, AlumnoService.Datos data, Map<String, Object> before) {
        }
        List<Pending> pending = new ArrayList<>();
        List<Map<String, Object>> rows = new ArrayList<>();
        int errors = 0;
        for (int i = 1; i < table.size(); i++) {
            List<String> raw = table.get(i);
            String dni = dni(cell(raw, index, "dni"), cell(raw, index, "tipo"));
            List<String> problems = new ArrayList<>();
            String action = "NUEVO";
            try {
                if (times.getOrDefault(dni, 0) > 1) throw ApiException.bad("El DNI está repetido en el archivo");
                UUID id = alumnos.idPorDni(dni).orElse(null);
                Map<String, Object> before = id == null ? null : alumnos.foto(id);
                if (before != null) AlumnoService.exigirAula(before.get("aula_id"));
                String roomName = cell(raw, index, "aula");
                UUID room = before == null ? null : (UUID) before.get("aula_id");
                if (!roomName.isEmpty()) {
                    room = rooms.get(Texto.clave(roomName));
                    if (room == null) throw ApiException.bad("No existe el aula «" + roomName + "»");
                    if (!Actual.usuario().veAula(room)) throw ApiException.bad("El aula «" + roomName + "» no está asignada a tu usuario");
                }
                var data = new AlumnoService.Datos(text(raw, index, "tipo", before, "tipo_documento"), dni,
                        text(raw, index, "nombres", before, "nombres"),
                        text(raw, index, "apellidos", before, "apellidos"),
                        text(raw, index, "carrera", before, "carrera"),
                        text(raw, index, "condicion", before, "condicion"),
                        room,
                        text(raw, index, "telefono", before, "telefono"),
                        text(raw, index, "estado", before, "estado"),
                        cell(raw, index, "alta").isEmpty() ? (before == null ? null : (LocalDate) before.get("fecha_alta"))
                                : date(cell(raw, index, "alta")),
                        cell(raw, index, "mensualidad").isEmpty() ? (before == null ? null : (BigDecimal) before.get("mensualidad"))
                                : number(cell(raw, index, "mensualidad"), "La mensualidad no es un número"),
                        cell(raw, index, "dia").isEmpty() ? (before == null ? null : (Integer) before.get("dia_pago"))
                                : integer(cell(raw, index, "dia")),
                        before == null ? null : (LocalDate) before.get("cobro_desde"));
                var valid = alumnos.validar(data);
                if (before != null) action = same(valid, before) ? "SIN_CAMBIOS" : "ACTUALIZA";
                pending.add(new Pending(id, valid, before));
            } catch (ApiException e) {
                problems.add(e.getMessage());
                action = "ERROR";
                errors++;
            }
            rows.add(Db.p("fila", i + 1, "celdas", raw, "dni", dni, "accion", action, "errores", problems));
        }
        int created = 0;
        int updated = 0;
        List<CuentaAlumnoService.Acceso> accesos = new ArrayList<>();
        if (confirm) {
            if (errors > 0) throw ApiException.bad("Corrige las " + errors + " filas con error antes de importar");
            // Todo el cifrado va antes de la primera anotación en la bitácora (ver CuentaAlumnoService.generar).
            Map<String, String> hashes = claves.cifrarDocumentos(
                    pending.stream().filter(item -> item.id() == null).map(item -> item.data().dni()).toList());
            for (Pending item : pending) {
                if (item.id() == null) {
                    UUID id = UUID.randomUUID();
                    accesos.add(alumnos.insertarConAcceso(id, item.data(), hashes.get(item.data().dni())));
                    bitacora.registrar("IMPORTAR", "alumno", id, "Registró por importación al alumno DNI " + item.data().dni(),
                            null, alumnos.foto(id));
                    created++;
                } else if (!same(item.data(), item.before())) {
                    alumnos.actualizar(item.id(), item.data(), item.before());
                    bitacora.registrar("IMPORTAR", "alumno", item.id(), "Actualizó por importación al alumno DNI " + item.data().dni(),
                            item.before(), alumnos.foto(item.id()));
                    updated++;
                }
            }
            bitacora.registrar("IMPORTAR", "alumno", null,
                    "Importación de alumnos: " + created + " nuevos y " + updated + " actualizados");
        }
        return Map.of("titulos", header, "filas", rows, "errores", errors, "creados", created, "actualizados", updated,
                "accesos", accesos);
    }

    private static boolean same(AlumnoService.Datos d, Map<String, Object> b) {
        return Objects.equals(d.tipoDocumento(), b.get("tipo_documento")) && Objects.equals(d.nombres(), b.get("nombres")) && Objects.equals(d.apellidos(), b.get("apellidos"))
                && Objects.equals(d.carrera(), b.get("carrera")) && Objects.equals(d.condicion(), b.get("condicion"))
                && Objects.equals(d.aulaId(), b.get("aula_id")) && Objects.equals(d.telefono(), b.get("telefono"))
                && Objects.equals(d.estado(), b.get("estado")) && Objects.equals(d.fechaAlta(), b.get("fecha_alta"))
                && Objects.equals(d.diaPago(), b.get("dia_pago"))
                && (d.mensualidad() == null ? b.get("mensualidad") == null
                : b.get("mensualidad") != null && d.mensualidad().compareTo((BigDecimal) b.get("mensualidad")) == 0);
    }

    private static String cell(List<String> row, Map<String, Integer> index, String key) {
        Integer i = index.get(key);
        return i == null || i >= row.size() || row.get(i) == null ? "" : row.get(i).trim();
    }

    /** Una celda vacía conserva el dato que ya tenía el alumno. */
    private static String text(List<String> row, Map<String, Integer> index, String key, Map<String, Object> before, String column) {
        String value = cell(row, index, key);
        if (!value.isEmpty()) return value;
        return before == null ? null : (String) before.get(column);
    }

    private static String dni(String value, String tipo) {
        String limpio = value.replaceAll("\\s", "").toUpperCase(java.util.Locale.ROOT);
        // Excel suele quitar el cero inicial de un DNI: solo se completa un DNI de 7 dígitos.
        // Un CE o pasaporte no se toca; si está mal, la validación lo marca.
        boolean esDni = Texto.clave(tipo).isEmpty() || Texto.clave(tipo).equals("dni");
        return esDni && limpio.matches("\\d{7}") ? "0" + limpio : limpio;
    }

    private static LocalDate date(String value) {
        for (String pattern : List.of("yyyy-MM-dd", "d/M/yyyy", "d-M-yyyy")) {
            try {
                return LocalDate.parse(value, DateTimeFormatter.ofPattern(pattern));
            } catch (DateTimeParseException e) {
                // se prueba el siguiente formato
            }
        }
        throw ApiException.bad("Fecha no válida: " + value + " (usa día/mes/año)");
    }

    private static BigDecimal number(String value, String message) {
        try {
            return new BigDecimal(value.replace("S/", "").replace(",", ".").trim());
        } catch (NumberFormatException e) {
            throw ApiException.bad(message);
        }
    }

    private static Integer integer(String value) {
        if (!value.matches("\\d{1,2}")) throw ApiException.bad("El día de pago va de 1 a 31");
        return Integer.valueOf(value);
    }
}
