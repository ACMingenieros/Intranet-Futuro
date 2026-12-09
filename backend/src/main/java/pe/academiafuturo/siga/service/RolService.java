package pe.academiafuturo.siga.service;

import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.academiafuturo.siga.common.ApiException;
import pe.academiafuturo.siga.common.Auditoria;
import pe.academiafuturo.siga.common.Db;
import pe.academiafuturo.siga.common.Texto;
import pe.academiafuturo.siga.security.Permiso;
import pe.academiafuturo.siga.security.UsuarioActual;

/** Roles que crea el superadministrador: un nombre y una lista de permisos del catálogo. */
@Service
public class RolService {
    private final Db db;
    private final Auditoria bitacora;

    public RolService(Db db, Auditoria bitacora) {
        this.db = db;
        this.bitacora = bitacora;
    }

    public record Datos(String nombre, String descripcion, List<String> permisos) {
    }

    /** Catálogo para las pantallas: código, grupo y explicación de cada permiso asignable. */
    public List<Map<String, Object>> catalogo() {
        return Arrays.stream(Permiso.values()).filter(Permiso::asignable)
                .map(p -> Db.p("codigo", p.name(), "grupo", p.grupo(), "descripcion", p.descripcion())).toList();
    }

    public List<Map<String, Object>> listar() {
        var roles = db.list("""
                SELECT r.id, r.nombre, r.descripcion, r.superadmin,
                       (SELECT count(*) FROM usuario u WHERE u.rol_id = r.id) AS usuarios
                  FROM rol r ORDER BY r.superadmin DESC, r.nombre
                """);
        Map<Object, List<String>> permisos = new HashMap<>();
        db.list("SELECT rol_id AS r, permiso AS p FROM rol_permiso ORDER BY permiso")
                .forEach(r -> permisos.computeIfAbsent(r.get("r"), k -> new ArrayList<>()).add((String) r.get("p")));
        List<String> todos = UsuarioActual.deSuperadmin().stream().map(Enum::name).sorted().toList();
        roles.forEach(r -> r.put("permisos", (Boolean) r.get("superadmin") ? todos : permisos.getOrDefault(r.get("id"), List.of())));
        return roles;
    }

    /** Permisos de un rol tal como los usa el servidor (el superadministrador, todos). */
    public Set<Permiso> permisosDe(UUID rolId) {
        Map<String, Object> rol = db.require("SELECT superadmin FROM rol WHERE id = :id", Db.p("id", rolId), "Rol no encontrado");
        if ((Boolean) rol.get("superadmin")) return UsuarioActual.deSuperadmin();
        Set<Permiso> out = EnumSet.noneOf(Permiso.class);
        db.list("SELECT permiso FROM rol_permiso WHERE rol_id = :id", Db.p("id", rolId))
                .forEach(r -> out.add(Permiso.valueOf((String) r.get("permiso"))));
        return out;
    }

    public static List<String> validarPermisos(List<String> permisos) {
        List<String> out = permisos == null ? List.of() : permisos.stream().distinct().sorted().toList();
        for (String p : out) {
            Permiso permiso;
            try {
                permiso = Permiso.valueOf(p);
            } catch (IllegalArgumentException e) {
                throw ApiException.bad("Permiso desconocido: " + p);
            }
            if (!permiso.asignable()) throw ApiException.bad("Ese permiso no se puede asignar: " + p);
        }
        return out;
    }

    @Transactional
    public UUID guardar(UUID id, Datos d) {
        String nombre = Texto.limpio(d.nombre());
        if (nombre == null || nombre.length() > 60) throw ApiException.bad("Escribe el nombre del rol (hasta 60 caracteres)");
        String descripcion = Texto.limpio(d.descripcion());
        if (descripcion != null && descripcion.length() > 300) throw ApiException.bad("La descripción es demasiado larga");
        List<String> permisos = validarPermisos(d.permisos());
        if (permisos.isEmpty()) throw ApiException.bad("Marca al menos un permiso");
        if (db.count("SELECT count(*) FROM rol WHERE lower(nombre) = lower(:n) AND id IS DISTINCT FROM CAST(:id AS uuid)",
                Db.p("n", nombre, "id", id == null ? null : id.toString())) > 0)
            throw ApiException.conflict("Ya existe un rol con ese nombre");
        Map<String, Object> before = null;
        if (id == null) {
            id = UUID.randomUUID();
            db.run("INSERT INTO rol (id, nombre, descripcion) VALUES (:id, :nombre, :descripcion)",
                    Db.p("id", id, "nombre", nombre, "descripcion", descripcion));
        } else {
            before = foto(id);
            if ((Boolean) before.get("superadmin")) throw ApiException.bad("El rol Superadministrador no se modifica");
            db.run("UPDATE rol SET nombre = :nombre, descripcion = :descripcion WHERE id = :id",
                    Db.p("id", id, "nombre", nombre, "descripcion", descripcion));
            db.run("DELETE FROM rol_permiso WHERE rol_id = :id", Db.p("id", id));
        }
        for (String p : permisos)
            db.run("INSERT INTO rol_permiso (rol_id, permiso) VALUES (:id, :p)", Db.p("id", id, "p", p));
        bitacora.registrar(before == null ? "CREAR" : "EDITAR", "rol", id,
                (before == null ? "Creó" : "Editó") + " el rol " + nombre, before, foto(id));
        return id;
    }

    @Transactional
    public void eliminar(UUID id) {
        Map<String, Object> before = foto(id);
        if ((Boolean) before.get("superadmin")) throw ApiException.bad("El rol Superadministrador no se elimina");
        long usuarios = db.count("SELECT count(*) FROM usuario WHERE rol_id = :id", Db.p("id", id));
        if (usuarios > 0)
            throw ApiException.conflict("Hay " + usuarios + " usuario(s) con este rol. Cámbiales el rol antes de eliminarlo.");
        db.run("DELETE FROM rol WHERE id = :id", Db.p("id", id));
        bitacora.registrar("ELIMINAR", "rol", id, "Eliminó el rol " + before.get("nombre"), before, null);
    }

    private Map<String, Object> foto(UUID id) {
        Map<String, Object> rol = db.require("SELECT nombre, descripcion, superadmin FROM rol WHERE id = :id",
                Db.p("id", id), "Rol no encontrado");
        rol.put("permisos", db.list("SELECT permiso FROM rol_permiso WHERE rol_id = :id ORDER BY permiso", Db.p("id", id))
                .stream().map(r -> r.get("permiso")).toList());
        return rol;
    }
}
