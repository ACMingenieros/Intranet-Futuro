package pe.academiafuturo.siga.service;

import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.academiafuturo.siga.common.ApiException;
import pe.academiafuturo.siga.common.Auditoria;
import pe.academiafuturo.siga.common.Db;
import pe.academiafuturo.siga.common.Texto;
import pe.academiafuturo.siga.security.*;

/**
 * Cuentas del personal. Para que nadie se dé más poder del que tiene: solo el superadministrador maneja
 * cuentas de superadministrador, y quien no lo es solo asigna roles y permisos que él mismo ya tiene.
 */
@Service
public class UsuarioService {
    private final Db db;
    private final Claves claves;
    private final Auditoria bitacora;
    private final RolService roles;

    public UsuarioService(Db db, Claves claves, Auditoria bitacora, RolService roles) {
        this.db = db;
        this.claves = claves;
        this.bitacora = bitacora;
        this.roles = roles;
    }

    public record Datos(String login, String nombre, UUID rolId, List<UUID> aulaIds, Boolean activo, String clave) {
    }

    public List<Map<String, Object>> listar() {
        var users = db.list("""
                SELECT u.id, u.login, u.nombre, u.rol_id AS "rolId", r.nombre AS rol, r.superadmin, u.activo,
                       u.debe_cambiar_clave AS "debeCambiarClave",
                       (SELECT max(fecha) FROM bitacora b WHERE b.usuario_id = u.id AND b.accion = 'LOGIN') AS "ultimoIngreso"
                  FROM usuario u JOIN rol r ON r.id = u.rol_id
                 WHERE u.tipo = 'PERSONAL' ORDER BY u.activo DESC, u.nombre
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

    /** Quien no es superadministrador no puede tocar a un superadministrador ni repartir permisos que no tiene. */
    private void puedeAsignar(UUID rolId, Collection<Permiso> extras) {
        UsuarioActual me = Actual.usuario();
        if (me.superadmin()) return;
        Set<Permiso> pedidos = EnumSet.noneOf(Permiso.class);
        pedidos.addAll(roles.permisosDe(rolId));
        pedidos.addAll(extras);
        if (esRolSuperadmin(rolId) || !me.permisos().containsAll(pedidos))
            throw ApiException.forbidden("Solo puedes asignar roles y permisos que tú también tienes");
    }

    private boolean esRolSuperadmin(UUID rolId) {
        return (Boolean) db.require("SELECT superadmin FROM rol WHERE id = :id", Db.p("id", rolId), "Rol no encontrado")
                .get("superadmin");
    }

    private void tocable(Map<String, Object> user) {
        if ((Boolean) user.get("superadmin") && !Actual.usuario().superadmin())
            throw ApiException.forbidden("Solo un superadministrador puede cambiar a otro superadministrador");
    }

    @Transactional
    public UUID crear(Datos d) {
        String login = d.login() == null ? "" : d.login().trim().toLowerCase();
        if (!login.matches("[a-z0-9._@-]{3,60}"))
            throw ApiException.bad("El usuario debe tener de 3 a 60 caracteres: letras sin tilde, números, punto, guion o @");
        // Los usuarios solo con números quedan para los alumnos (su usuario es el DNI o CE).
        if (login.matches("[0-9]+")) throw ApiException.bad("El usuario del personal debe tener al menos una letra");
        String nombre = nombre(d.nombre());
        if (d.rolId() == null) throw ApiException.bad("Elige un rol");
        puedeAsignar(d.rolId(), List.of());
        if (db.count("SELECT count(*) FROM usuario WHERE lower(login) = :login", Db.p("login", login)) > 0)
            throw ApiException.conflict("Ese nombre de usuario ya existe");
        UUID id = UUID.randomUUID();
        db.run("""
                INSERT INTO usuario (id, login, nombre, password_hash, rol_id, tipo, activo, debe_cambiar_clave)
                VALUES (:id, :login, :nombre, :hash, :rol, 'PERSONAL', TRUE, TRUE)
                """, Db.p("id", id, "login", login, "nombre", nombre, "hash", claves.cifrar(d.clave()), "rol", d.rolId()));
        asignarAulas(id, d.rolId(), d.aulaIds());
        Map<String, Object> after = foto(id);
        bitacora.registrar("CREAR", "usuario", id, "Creó el usuario " + login + " con rol " + after.get("rol"), null, after);
        return id;
    }

    @Transactional
    public void editar(UUID id, Datos d) {
        Map<String, Object> before = foto(id);
        tocable(before);
        UUID rol = d.rolId() == null ? (UUID) before.get("rol_id") : d.rolId();
        boolean activo = d.activo() == null ? (Boolean) before.get("activo") : d.activo();
        UsuarioActual me = Actual.usuario();
        if (me.id().equals(id) && (!activo || !rol.equals(before.get("rol_id"))))
            throw ApiException.bad("No puedes desactivar tu propia cuenta ni cambiar tu rol");
        if (!rol.equals(before.get("rol_id"))) puedeAsignar(rol, List.of());
        boolean pierdeSuper = (Boolean) before.get("superadmin") && (!esRolSuperadmin(rol) || !activo);
        if (pierdeSuper && db.count("""
                SELECT count(*) FROM usuario u JOIN rol r ON r.id = u.rol_id WHERE r.superadmin AND u.activo AND u.id <> :id
                """, Db.p("id", id)) == 0)
            throw ApiException.bad("Debe quedar al menos un superadministrador activo");
        db.run("UPDATE usuario SET nombre = :nombre, rol_id = :rol, activo = :activo WHERE id = :id",
                Db.p("nombre", nombre(d.nombre()), "rol", rol, "activo", activo, "id", id));
        asignarAulas(id, rol, d.aulaIds());
        if (!activo || !rol.equals(before.get("rol_id"))) cerrarSesiones(id);
        bitacora.registrar("EDITAR", "usuario", id, "Editó el usuario " + before.get("login"), before, foto(id));
    }

    @Transactional
    public void restablecerClave(UUID id, String clave) {
        Map<String, Object> user = foto(id);
        tocable(user);
        if (Actual.usuario().id().equals(id)) throw ApiException.bad("Tu propia contraseña se cambia desde «Mi contraseña»");
        db.run("UPDATE usuario SET password_hash = :hash, debe_cambiar_clave = TRUE WHERE id = :id",
                Db.p("hash", claves.cifrar(clave), "id", id));
        cerrarSesiones(id);
        bitacora.registrar("CAMBIO_CLAVE", "usuario", id, "Restableció la contraseña de " + user.get("login"));
    }

    /** Permisos que la persona tiene además de los de su rol. */
    @Transactional
    public void permisosExtra(UUID id, List<String> permisos) {
        List<String> nuevos = RolService.validarPermisos(permisos);
        Map<String, Object> before = foto(id);
        tocable(before);
        List<String> actuales = db.list("SELECT permiso FROM usuario_permiso WHERE usuario_id = :id ORDER BY permiso",
                Db.p("id", id)).stream().map(r -> (String) r.get("permiso")).toList();
        if (actuales.equals(nuevos)) return;
        Set<Permiso> agregados = EnumSet.noneOf(Permiso.class);
        nuevos.stream().filter(p -> !actuales.contains(p)).forEach(p -> agregados.add(Permiso.valueOf(p)));
        puedeAsignar((UUID) before.get("rol_id"), agregados);
        db.run("DELETE FROM usuario_permiso WHERE usuario_id = :id", Db.p("id", id));
        for (String p : nuevos)
            db.run("INSERT INTO usuario_permiso (usuario_id, permiso) VALUES (:id, :p)", Db.p("id", id, "p", p));
        bitacora.registrar("EDITAR", "usuario", id, "Permisos adicionales de " + before.get("login") + ": "
                + (nuevos.isEmpty() ? "ninguno" : String.join(", ", nuevos)), before, foto(id));
    }

    private void cerrarSesiones(UUID userId) {
        db.run("UPDATE sesion_renovacion SET revocado_en = now() WHERE usuario_id = :id AND revocado_en IS NULL",
                Db.p("id", userId));
    }

    /** Las aulas asignadas solo importan si el rol no trabaja con todas. */
    private void asignarAulas(UUID userId, UUID rolId, List<UUID> aulaIds) {
        db.run("DELETE FROM usuario_aula WHERE usuario_id = :id", Db.p("id", userId));
        if (aulaIds == null || roles.permisosDe(rolId).contains(Permiso.TODAS_LAS_AULAS)) return;
        for (UUID aulaId : new LinkedHashSet<>(aulaIds)) {
            db.require("SELECT id FROM aula WHERE id = :id", Db.p("id", aulaId), "Aula no encontrada");
            db.run("INSERT INTO usuario_aula (usuario_id, aula_id) VALUES (:u, :a)", Db.p("u", userId, "a", aulaId));
        }
    }

    private Map<String, Object> foto(UUID id) {
        Map<String, Object> user = db.require("""
                SELECT u.login, u.nombre, u.rol_id, r.nombre AS rol, r.superadmin, u.activo
                  FROM usuario u JOIN rol r ON r.id = u.rol_id WHERE u.id = :id AND u.tipo = 'PERSONAL'
                """, Db.p("id", id), "Usuario no encontrado");
        user.put("aulas", db.list("""
                SELECT a.nombre FROM usuario_aula ua JOIN aula a ON a.id = ua.aula_id
                 WHERE ua.usuario_id = :id ORDER BY a.nombre
                """, Db.p("id", id)).stream().map(r -> r.get("nombre")).toList());
        user.put("permisosExtra", db.list("SELECT permiso FROM usuario_permiso WHERE usuario_id = :id ORDER BY permiso",
                Db.p("id", id)).stream().map(r -> r.get("permiso")).toList());
        return user;
    }

    private static String nombre(String value) {
        String nombre = Texto.limpio(value);
        if (nombre == null || nombre.length() > 160) throw ApiException.bad("Escribe el nombre de la persona");
        return nombre;
    }
}
