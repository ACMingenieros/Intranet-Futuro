package pe.academiafuturo.siga.service;

import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.academiafuturo.siga.common.*;

@Service
public class ApoderadoService {
    private final Db db;
    private final Auditoria bitacora;

    public ApoderadoService(Db db, Auditoria bitacora) {
        this.db = db;
        this.bitacora = bitacora;
    }

    public record Datos(String dni, String nombres, String apellidos, String telefono, String parentesco, List<UUID> alumnoIds) {
    }

    public List<Map<String, Object>> listar() {
        var rows = db.list("""
                SELECT id, dni, nombres, apellidos, telefono, parentesco FROM familiar ORDER BY apellidos, nombres
                """);
        Map<Object, List<Map<String, Object>>> links = new HashMap<>();
        db.list("""
                SELECT fa.familiar_id AS f, s.id, s.nombres, s.apellidos FROM familiar_alumno fa
                  JOIN alumno s ON s.id = fa.alumno_id ORDER BY s.apellidos
                """).forEach(r -> links.computeIfAbsent(r.remove("f"), k -> new ArrayList<>()).add(r));
        rows.forEach(r -> r.put("alumnos", links.getOrDefault(r.get("id"), List.of())));
        return rows;
    }

    @Transactional
    public UUID guardar(UUID id, Datos d) {
        String nombres = AulaService.texto(d.nombres(), 100, "Faltan los nombres");
        String apellidos = AulaService.texto(d.apellidos(), 100, "Faltan los apellidos");
        String parentesco = AulaService.texto(d.parentesco(), 30, "Indica el parentesco");
        String dni = Texto.limpio(d.dni());
        if (dni != null && !dni.matches("\\d{8}")) throw ApiException.bad("El DNI debe tener 8 dígitos");
        String telefono = Texto.limpio(d.telefono());
        if (telefono != null && !telefono.matches("[0-9+ ()-]{6,20}")) throw ApiException.bad("El teléfono no es válido");
        var p = Db.p("dni", dni, "nombres", nombres, "apellidos", apellidos, "telefono", telefono, "parentesco", parentesco);
        Map<String, Object> before = null;
        if (id == null) {
            id = UUID.randomUUID();
            p.put("id", id);
            db.run("""
                    INSERT INTO familiar (id, dni, nombres, apellidos, telefono, parentesco)
                    VALUES (:id, :dni, :nombres, :apellidos, :telefono, :parentesco)
                    """, p);
        } else {
            before = foto(id);
            p.put("id", id);
            db.run("""
                    UPDATE familiar SET dni = :dni, nombres = :nombres, apellidos = :apellidos, telefono = :telefono,
                           parentesco = :parentesco WHERE id = :id
                    """, p);
            db.run("DELETE FROM familiar_alumno WHERE familiar_id = :id", p);
        }
        for (UUID alumnoId : new LinkedHashSet<>(d.alumnoIds() == null ? List.<UUID>of() : d.alumnoIds())) {
            db.require("SELECT id FROM alumno WHERE id = :id", Db.p("id", alumnoId), "Alumno no encontrado");
            db.run("INSERT INTO familiar_alumno (familiar_id, alumno_id) VALUES (:f, :a)", Db.p("f", id, "a", alumnoId));
        }
        bitacora.registrar(before == null ? "CREAR" : "EDITAR", "apoderado", id,
                (before == null ? "Registró" : "Editó") + " al apoderado " + apellidos + ", " + nombres, before, foto(id));
        return id;
    }

    @Transactional
    public void eliminar(UUID id) {
        Map<String, Object> before = foto(id);
        db.run("DELETE FROM familiar WHERE id = :id", Db.p("id", id));
        bitacora.registrar("ELIMINAR", "apoderado", id,
                "Eliminó al apoderado " + before.get("apellidos") + ", " + before.get("nombres"), before, null);
    }

    private Map<String, Object> foto(UUID id) {
        Map<String, Object> row = db.require(
                "SELECT dni, nombres, apellidos, telefono, parentesco FROM familiar WHERE id = :id", Db.p("id", id),
                "Apoderado no encontrado");
        row.put("alumnos", db.list("""
                SELECT s.dni FROM familiar_alumno fa JOIN alumno s ON s.id = fa.alumno_id
                 WHERE fa.familiar_id = :id ORDER BY s.dni
                """, Db.p("id", id)).stream().map(r -> r.get("dni")).toList());
        return row;
    }
}
