package pe.academiafuturo.siga.service;

import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.academiafuturo.siga.common.*;

/** Importa apoderados y los vincula con estudiantes mediante el DNI del estudiante. */
@Service
public class ImportacionApoderadoService {
    private static final Map<String, String> COLUMNAS = Map.ofEntries(
            Map.entry("dni apoderado", "dni"), Map.entry("dni del apoderado", "dni"), Map.entry("documento apoderado", "dni"),
            Map.entry("nombres apoderado", "nombres"), Map.entry("nombres del apoderado", "nombres"),
            Map.entry("apellidos apoderado", "apellidos"), Map.entry("apellidos del apoderado", "apellidos"),
            Map.entry("telefono", "telefono"), Map.entry("celular", "telefono"),
            Map.entry("parentesco", "parentesco"), Map.entry("relacion", "parentesco"),
            Map.entry("dni estudiante", "estudiante"), Map.entry("dni del estudiante", "estudiante"),
            Map.entry("dni hijo", "estudiante"), Map.entry("dni del hijo", "estudiante"),
            Map.entry("dni alumno", "estudiante"), Map.entry("dni del alumno", "estudiante"));
    private final Db db;
    private final Auditoria bitacora;

    public ImportacionApoderadoService(Db db, Auditoria bitacora) {
        this.db = db;
        this.bitacora = bitacora;
    }

    private static final class Apoderado {
        final String key, dni, nombres, apellidos, telefono, parentesco;
        UUID id;
        final Set<UUID> hijos = new LinkedHashSet<>();
        final Set<UUID> existentes = new HashSet<>();
        final Set<String> dnisHijos = new HashSet<>();
        Apoderado(String key, String dni, String nombres, String apellidos, String telefono, String parentesco, UUID id) {
            this.key = key; this.dni = dni; this.nombres = nombres; this.apellidos = apellidos;
            this.telefono = telefono; this.parentesco = parentesco; this.id = id;
        }
    }

    public byte[] plantilla() {
        List<String> headers = List.of("DNI apoderado (opcional)", "Nombres apoderado", "Apellidos apoderado", "Teléfono", "Parentesco", "DNI del estudiante");
        return new Excel.Libro().hoja("Apoderados", headers, List.of())
                .columnaTexto(0, 0).columnaTexto(0, 3).columnaTexto(0, 5)
                .ancho(0, 0, 24).ancho(0, 1, 26).ancho(0, 2, 28).ancho(0, 3, 18).ancho(0, 4, 18).ancho(0, 5, 24)
                .bytes();
    }

    @Transactional
    public Map<String, Object> procesar(List<List<String>> table, boolean confirmar) {
        if (table == null || table.size() < 2) throw ApiException.bad("El archivo debe tener encabezados y al menos una vinculación");
        Map<String, Integer> index = new HashMap<>();
        List<String> headers = table.getFirst();
        for (int i = 0; i < headers.size(); i++) {
            String key = COLUMNAS.get(Texto.clave(headers.get(i)));
            if (key != null) index.putIfAbsent(key, i);
        }
        for (String required : List.of("nombres", "apellidos", "parentesco", "estudiante"))
            if (!index.containsKey(required)) throw ApiException.bad("Falta la columna " + switch (required) {
                case "nombres" -> "Nombres apoderado"; case "apellidos" -> "Apellidos apoderado";
                case "parentesco" -> "Parentesco"; default -> "DNI del estudiante";
            });

        Map<String, Apoderado> groups = new LinkedHashMap<>();
        List<Map<String, Object>> preview = new ArrayList<>();
        int errors = 0, linked = 0, unchanged = 0;
        for (int i = 1; i < table.size(); i++) {
            List<String> raw = table.get(i);
            if (raw.stream().allMatch(v -> v == null || v.isBlank())) continue;
            List<String> problems = new ArrayList<>();
            String action = "ERROR";
            String dni = cell(raw, index, "dni").replaceAll("\\s", "");
            String nombres = cell(raw, index, "nombres");
            String apellidos = cell(raw, index, "apellidos");
            String telefono = cell(raw, index, "telefono");
            String parentesco = cell(raw, index, "parentesco");
            String hijoDni = documento(cell(raw, index, "estudiante"));
            try {
                if (nombres.isBlank()) throw ApiException.bad("Faltan los nombres del apoderado");
                if (apellidos.isBlank()) throw ApiException.bad("Faltan los apellidos del apoderado");
                if (!dni.isEmpty() && !dni.matches("\\d{8}")) throw ApiException.bad("El DNI del apoderado debe tener 8 dígitos");
                if (Documento.buscable(hijoDni) == null) throw ApiException.bad("El documento del estudiante no es válido");
                if (!telefono.isEmpty() && !telefono.matches("[0-9+ ()-]{6,20}")) throw ApiException.bad("El teléfono no es válido");
                if (parentesco.isBlank()) throw ApiException.bad("Indica el parentesco");
                UUID hijo = db.one("SELECT id FROM alumno WHERE dni = :dni", Db.p("dni", hijoDni))
                        .map(r -> (UUID) r.get("id")).orElseThrow(() -> ApiException.notFound("Estudiante no encontrado para el documento " + hijoDni));
                String key = !dni.isEmpty() ? "dni:" + dni : "datos:" + Texto.clave(nombres + " " + apellidos + " " + telefono + " " + parentesco);
                Apoderado parent = groups.get(key);
                if (parent == null) {
                    UUID existing = dni.isEmpty() ? null : db.one("SELECT id FROM familiar WHERE dni = :dni ORDER BY apellidos, nombres LIMIT 1", Db.p("dni", dni))
                            .map(r -> (UUID) r.get("id")).orElse(null);
                    if (existing != null) {
                        Map<String, Object> stored = db.require("SELECT nombres, apellidos FROM familiar WHERE id = :id", Db.p("id", existing), "Apoderado no encontrado");
                        if (!Texto.clave(nombres).equals(Texto.clave((String) stored.get("nombres")))
                                || !Texto.clave(apellidos).equals(Texto.clave((String) stored.get("apellidos"))))
                            throw ApiException.bad("El DNI ya pertenece a otro apoderado");
                    }
                    parent = new Apoderado(key, dni.isEmpty() ? null : dni, nombres, apellidos, telefono.isEmpty() ? null : telefono, parentesco, existing);
                    groups.put(key, parent);
                } else if (!Texto.clave(parent.nombres).equals(Texto.clave(nombres))
                        || !Texto.clave(parent.apellidos).equals(Texto.clave(apellidos))
                        || !Objects.equals(parent.telefono, telefono.isEmpty() ? null : telefono)
                        || !Texto.clave(parent.parentesco).equals(Texto.clave(parentesco))) {
                    throw ApiException.bad("Los datos del apoderado no coinciden con las filas anteriores del mismo DNI");
                }
                if (!parent.dnisHijos.add(hijoDni)) throw ApiException.bad("El DNI del estudiante está repetido para este apoderado en el archivo");
                boolean exists = parent.id != null && db.count("SELECT count(*) FROM familiar_alumno WHERE familiar_id = :f AND alumno_id = :a", Db.p("f", parent.id, "a", hijo)) > 0;
                parent.hijos.add(hijo);
                if (exists) { parent.existentes.add(hijo); action = "SIN_CAMBIOS"; unchanged++; }
                else { action = parent.id == null && parent.hijos.size() == 1 ? "NUEVO" : "VINCULA"; linked++; }
            } catch (ApiException e) { problems.add(e.getMessage()); errors++; }
            preview.add(Db.p("fila", i + 1, "celdas", raw, "dni", hijoDni, "accion", action, "errores", problems));
        }
        if (preview.isEmpty()) throw ApiException.bad("No se encontraron filas de apoderados para importar");
        int created = 0;
        if (confirmar) {
            if (errors > 0) throw ApiException.bad("Corrige las " + errors + " filas con error antes de importar");
            for (Apoderado parent : groups.values()) {
                if (parent.id == null) {
                    parent.id = UUID.randomUUID();
                    db.run("INSERT INTO familiar (id, dni, nombres, apellidos, telefono, parentesco) VALUES (:id, :dni, :nombres, :apellidos, :telefono, :parentesco)",
                            Db.p("id", parent.id, "dni", parent.dni, "nombres", parent.nombres, "apellidos", parent.apellidos,
                                    "telefono", parent.telefono, "parentesco", parent.parentesco));
                    bitacora.registrar("IMPORTAR", "apoderado", parent.id, "Registró por importación al apoderado " + parent.apellidos + ", " + parent.nombres);
                    created++;
                }
                for (UUID hijo : parent.hijos) if (!parent.existentes.contains(hijo))
                    db.run("INSERT INTO familiar_alumno (familiar_id, alumno_id) VALUES (:f, :a)", Db.p("f", parent.id, "a", hijo));
            }
            bitacora.registrar("IMPORTAR", "apoderado", null, "Importación de apoderados: " + created + " nuevos y " + linked + " vinculaciones");
        }
        return Map.of("titulos", headers, "filas", preview, "errores", errors, "nuevos", created, "vinculados", linked, "sinCambios", unchanged);
    }

    private static String cell(List<String> row, Map<String, Integer> index, String key) {
        Integer column = index.get(key);
        return column == null || column >= row.size() || row.get(column) == null ? "" : row.get(column).trim();
    }

    /** Completa el cero que Excel quita a un DNI, salvo que el número tal cual ya sea de alguien (un pasaporte). */
    private String documento(String value) {
        String cleaned = value.replaceAll("\\s", "").toUpperCase(Locale.ROOT);
        return cleaned.matches("\\d{7}") && db.count("SELECT count(*) FROM alumno WHERE dni = :dni", Db.p("dni", cleaned)) == 0
                ? "0" + cleaned : cleaned;
    }
}
