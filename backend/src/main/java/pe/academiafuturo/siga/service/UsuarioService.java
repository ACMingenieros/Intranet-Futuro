package pe.academiafuturo.siga.service;

import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.academiafuturo.siga.common.ApiException;
import pe.academiafuturo.siga.common.Auditoria;
import pe.academiafuturo.siga.common.Db;
import pe.academiafuturo.siga.common.Texto;
import pe.academiafuturo.siga.security.*;

@Service
public class UsuarioService {
    private final Db db;
    private final Claves claves;
    private final Auditoria bitacora;

    public UsuarioService(Db db, Claves claves, Auditoria bitacora) {
        this.db = db;
        this.claves = claves;
        this.bitacora = bitacora;
    }

    public record Datos(String login, String nombre, Rol rol, List<UUID> aulaIds, Boolean activo, String clave) {
    }

    public List<Map<String, Object>> listar() {
        var users = db.list("""
                SELECT id, login, nombre, rol, activo, debe_cambiar_clave AS "debeCambiarClave",
                       (SELECT max(fecha) FROM bitacora b WHERE b.usuario_id = u.id AND b.accion = 'LOGIN') AS "ultimoIngreso"
                  FROM usuario u ORDER BY activo DESC, nombre
                """);
        Map<Object, List<Object>> aulas = new HashMap<>();
        db.list("SELECT usuario_id AS u, aula_id AS a FROM usuario_aula")
                .forEach(r -> aulas.computeIfAbsent(r.get("u"), k -> new ArrayList<>()).add(r.get("a")));
        users.forEach(u -> u.put("aulaIds", aulas.getOrDefault(u.get("id"), List.of())));
        Map<Object, List<Object>> extras = new HashMap<>();
        db.list("SELECT usuario_id AS u, permiso AS p FROM usuario_permiso")
                .forEach(r -> extras.computeIfAbsent(r.get("u"), k -> new ArrayList<>()).add(r.get("p")));
        users.forEach(u -> u.put("permisosExtra", extras.getOrDefault(u.get("id"), List.of())));
        return users;
    }

    @Transactional
    public UUID crear(Datos d) {
        String login = d.login() == null ? "" : d.login().trim().toLowerCase();
        if (!login.matches("[a-z0-9._@-]{3,60}"))
            throw ApiException.bad("El usuario debe tener de 3 a 60 caracteres: letras sin tilde, números, punto, guion o @");
        String nombre = nombre(d.nombre());
        if (d.rol() == null) throw ApiException.bad("Elige un rol");
        if (db.count("SELECT count(*) FROM usuario WHERE lower(login) = :login", Db.p("login", login)) > 0)
            throw ApiException.conflict("Ese nombre de usuario ya existe");
        UUID id = UUID.randomUUID();
        db.run("""
                INSERT INTO usuario (id, login, nombre, password_hash, rol, activo, debe_cambiar_clave)
                VALUES (:id, :login, :nombre, :hash, :rol, TRUE, TRUE)
                """, Db.p("id", id, "login", login, "nombre", nombre, "hash", claves.cifrar(d.clave()),
                "rol", d.rol().name()));
        asignarAulas(id, d.rol(), d.aulaIds());
        bitacora.registrar("CREAR", "usuario", id, "Creó el usuario " + login + " con rol " + d.rol(),
                null, foto(id));
        return id;
    }

    @Transactional
    public void editar(UUID id, Datos d) {
        Map<String, Object> before = foto(id);
        Rol rol = d.rol() == null ? Rol.valueOf((String) before.get("rol")) : d.rol();
        boolean activo = d.activo() == null ? (Boolean) before.get("activo") : d.activo();
        UsuarioActual me = Actual.usuario();
        if (me.id().equals(id) && (!activo || rol != me.rol()))
            throw ApiException.bad("No puedes desactivar tu propia cuenta ni cambiar tu rol");
        boolean pierdeSuper = "SUPERADMIN".equals(before.get("rol")) && (rol != Rol.SUPERADMIN || !activo);
        if (pierdeSuper && db.count("SELECT count(*) FROM usuario WHERE rol = 'SUPERADMIN' AND activo AND id <> :id",
                Db.p("id", id)) == 0)
            throw ApiException.bad("Debe quedar al menos un superadministrador activo");
        db.run("UPDATE usuario SET nombre = :nombre, rol = :rol, activo = :activo WHERE id = :id",
                Db.p("nombre", nombre(d.nombre()), "rol", rol.name(), "activo", activo, "id", id));
        asignarAulas(id, rol, d.aulaIds());
        if (!activo || !rol.name().equals(before.get("rol"))) cerrarSesiones(id);
        bitacora.registrar("EDITAR", "usuario", id, "Editó el usuario " + before.get("login"), before, foto(id));
    }

    @Transactional
    public void restablecerClave(UUID id, String clave) {
        Map<String, Object> user = foto(id);
        if (Actual.usuario().id().equals(id)) throw ApiException.bad("Tu propia contraseña se cambia desde «Mi contraseña»");
        db.run("UPDATE usuario SET password_hash = :hash, debe_cambiar_clave = TRUE WHERE id = :id",
                Db.p("hash", claves.cifrar(clave), "id", id));
        cerrarSesiones(id);
        bitacora.registrar("CAMBIO_CLAVE", "usuario", id, "Restableció la contraseña de " + user.get("login"));
    }

    private void cerrarSesiones(UUID userId) {
        db.run("UPDATE sesion_renovacion SET revocado_en = now() WHERE usuario_id = :id AND revocado_en IS NULL",
                Db.p("id", userId));
    }

    private void asignarAulas(UUID userId, Rol rol, List<UUID> aulaIds) {
        db.run("DELETE FROM usuario_aula WHERE usuario_id = :id", Db.p("id", userId));
        if (rol != Rol.AUXILIAR || aulaIds == null) return;
        for (UUID aulaId : new LinkedHashSet<>(aulaIds)) {
            db.require("SELECT id FROM aula WHERE id = :id", Db.p("id", aulaId), "Aula no encontrada");
            db.run("INSERT INTO usuario_aula (usuario_id, aula_id) VALUES (:u, :a)", Db.p("u", userId, "a", aulaId));
        }
    }

    private Map<String, Object> foto(UUID id) {
        Map<String, Object> user = db.require("SELECT login, nombre, rol, activo FROM usuario WHERE id = :id",
                Db.p("id", id), "Usuario no encontrado");
        user.put("aulas", db.list("""
                SELECT a.nombre FROM usuario_aula ua JOIN aula a ON a.id = ua.aula_id
                 WHERE ua.usuario_id = :id ORDER BY a.nombre
                """, Db.p("id", id)).stream().map(r -> r.get("nombre")).toList());
        return user;
    }

    private static String nombre(String value) {
        String nombre = Texto.limpio(value);
        if (nombre == null || nombre.length() > 160) throw ApiException.bad("Escribe el nombre de la persona");
        return nombre;
    }

    /** Permisos que el administrador puede conceder además del rol. */
    private static final Set<String> CONCEDIBLES = Set.of("PAGOS_GESTIONAR", "PAGOS_VER");

    @Transactional
    public void permisosExtra(UUID id, List<String> permisos) {
        List<String> nuevos = permisos == null ? List.of() : permisos.stream().distinct().toList();
        for (String p : nuevos)
            if (!CONCEDIBLES.contains(p)) throw ApiException.bad("Ese permiso no se puede conceder: " + p);
        Map<String, Object> before = foto(id);
        db.run("DELETE FROM usuario_permiso WHERE usuario_id = :id", Db.p("id", id));
        for (String p : nuevos)
            db.run("INSERT INTO usuario_permiso (usuario_id, permiso) VALUES (:id, :p)", Db.p("id", id, "p", p));
        bitacora.registrar("EDITAR", "usuario", id, "Permisos adicionales de " + before.get("login") + ": "
                + (nuevos.isEmpty() ? "ninguno" : String.join(", ", nuevos)), before, foto(id));
    }

}
