package pe.academiafuturo.siga.service;

import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.academiafuturo.siga.common.ApiException;
import pe.academiafuturo.siga.common.Auditoria;
import pe.academiafuturo.siga.common.Db;
import pe.academiafuturo.siga.security.Actual;
import pe.academiafuturo.siga.security.Claves;
import pe.academiafuturo.siga.security.UsuarioActual;

/**
 * Cuenta del portal del alumno: usuario y contraseña inicial = su número de documento. No se le obliga a
 * cambiarla; el portal le avisa mientras siga siendo su documento. El personal nunca ve contraseñas.
 */
@Service
public class CuentaAlumnoService {
    private final Db db;
    private final Claves claves;
    private final Auditoria bitacora;

    public CuentaAlumnoService(Db db, Claves claves, Auditoria bitacora) {
        this.db = db;
        this.claves = claves;
        this.bitacora = bitacora;
    }

    /** Cuenta creada o restablecida; la contraseña es el documento, así que no viaja en la respuesta. */
    public record Acceso(UUID alumnoId, String alumno, String usuario) {
    }

    private static String login(String documento) {
        return documento.trim().toLowerCase();
    }

    private void libre(String login, UUID alumnoId) {
        if (db.count("SELECT count(*) FROM usuario WHERE lower(login) = :login AND alumno_id IS DISTINCT FROM :a",
                Db.p("login", login, "a", alumnoId)) > 0)
            throw ApiException.conflict("El usuario «" + login + "» ya lo usa otra cuenta del sistema. Cambia ese usuario del personal.");
    }

    /** Crea la cuenta, o devuelve su contraseña al documento si ya existe (y cierra sus sesiones). */
    @Transactional
    public Acceso generar(UUID alumnoId) {
        Map<String, Object> s = db.require("SELECT dni, aula_id AS aula FROM alumno WHERE id = :id",
                Db.p("id", alumnoId), "Alumno no encontrado");
        if (!Actual.usuario().veAula((UUID) s.get("aula"))) throw ApiException.forbidden("Ese alumno no es de tus aulas");
        return generar(alumnoId, claves.cifrarDocumento((String) s.get("dni")));
    }

    /**
     * Con la contraseña ya cifrada. Cifrar es lento a propósito y la bitácora atiende a uno por vez: se cifra
     * antes de la primera anotación para no tener esperando a todo el sistema.
     */
    Acceso generar(UUID alumnoId, String hash) {
        Map<String, Object> s = db.require("SELECT dni, nombres, apellidos FROM alumno WHERE id = :id",
                Db.p("id", alumnoId), "Alumno no encontrado");
        String nombre = s.get("nombres") + " " + s.get("apellidos");
        String documento = (String) s.get("dni");
        String login = login(documento);
        libre(login, alumnoId);
        Optional<UUID> cuenta = db.one("SELECT id FROM usuario WHERE alumno_id = :a", Db.p("a", alumnoId))
                .map(r -> (UUID) r.get("id"));
        if (cuenta.isPresent()) {
            db.run("""
                    UPDATE usuario SET login = :login, nombre = :nombre, password_hash = :hash, debe_cambiar_clave = FALSE,
                           activo = TRUE WHERE id = :id
                    """, Db.p("login", login, "nombre", nombre, "hash", hash, "id", cuenta.get()));
            db.run("UPDATE sesion_renovacion SET revocado_en = now() WHERE usuario_id = :id AND revocado_en IS NULL",
                    Db.p("id", cuenta.get()));
            bitacora.registrar("CAMBIO_CLAVE", "usuario", cuenta.get(),
                    "Restableció el acceso al portal de " + nombre + ": su contraseña vuelve a ser su documento");
        } else {
            UUID id = UUID.randomUUID();
            db.run("""
                    INSERT INTO usuario (id, login, nombre, password_hash, tipo, alumno_id, activo, debe_cambiar_clave)
                    VALUES (:id, :login, :nombre, :hash, 'ALUMNO', :a, TRUE, FALSE)
                    """, Db.p("id", id, "login", login, "nombre", nombre, "hash", hash, "a", alumnoId));
            bitacora.registrar("CREAR", "usuario", id, "Creó el acceso al portal de " + nombre + " (usuario " + login + ")");
        }
        return new Acceso(alumnoId, (String) s.get("apellidos") + ", " + s.get("nombres"), login);
    }

    /** Crea la cuenta de los alumnos no retirados de sus aulas que aún no tienen (por ejemplo, los registrados antes del portal). */
    @Transactional
    public List<Acceso> generarFaltantes() {
        UsuarioActual user = Actual.usuario();
        List<Acceso> out = new ArrayList<>();
        var faltan = db.list("""
                SELECT s.id, s.dni FROM alumno s WHERE s.estado <> 'RETIRADA' AND (:todas OR s.aula_id IN (:aulas))
                   AND NOT EXISTS (SELECT 1 FROM usuario u WHERE u.alumno_id = s.id)
                 ORDER BY s.apellidos, s.nombres
                """, Db.p("todas", user.todasLasAulas(), "aulas", Db.ids(user.aulas())));
        Map<String, String> hashes = claves.cifrarDocumentos(faltan.stream().map(r -> (String) r.get("dni")).toList());
        for (Map<String, Object> r : faltan) out.add(generar((UUID) r.get("id"), hashes.get((String) r.get("dni"))));
        return out;
    }

    /**
     * Cuentas creadas con la contraseña temporal aleatoria de antes y que el alumno nunca cambió: pasan a usar
     * su documento, sin obligarlo a cambiarla. Las contraseñas que el alumno ya eligió no se tocan.
     */
    @Transactional
    public int migrarTemporales() {
        var pendientes = db.list("""
                SELECT u.id, s.dni FROM usuario u JOIN alumno s ON s.id = u.alumno_id
                 WHERE u.tipo = 'ALUMNO' AND u.debe_cambiar_clave
                """);
        for (Map<String, Object> r : pendientes)
            db.run("UPDATE usuario SET password_hash = :hash, debe_cambiar_clave = FALSE WHERE id = :id",
                    Db.p("hash", claves.cifrarDocumento((String) r.get("dni")), "id", r.get("id")));
        if (!pendientes.isEmpty())
            bitacora.registrar("CAMBIO_CLAVE", "usuario", null,
                    pendientes.size() + " cuentas de alumno con contraseña temporal pasaron a usar su documento");
        return pendientes.size();
    }

    /** Si cambia el documento del alumno, cambia su usuario; y su contraseña, si seguía siendo el documento anterior. */
    void sincronizar(UUID alumnoId, String anterior, String documento) {
        String login = login(documento);
        libre(login, alumnoId);
        db.run("UPDATE usuario SET login = :login WHERE alumno_id = :a", Db.p("login", login, "a", alumnoId));
        db.one("SELECT password_hash AS hash FROM usuario WHERE alumno_id = :a", Db.p("a", alumnoId))
                .filter(r -> claves.coincide(anterior, (String) r.get("hash")))
                .ifPresent(r -> db.run("UPDATE usuario SET password_hash = :hash WHERE alumno_id = :a",
                        Db.p("hash", claves.cifrarDocumento(documento), "a", alumnoId)));
    }

    /** true si la contraseña del alumno sigue siendo su número de documento. */
    public boolean usaDocumento(UUID alumnoId) {
        return db.one("""
                SELECT s.dni, u.password_hash AS hash FROM usuario u JOIN alumno s ON s.id = u.alumno_id
                 WHERE u.alumno_id = :a
                """, Db.p("a", alumnoId))
                .map(r -> claves.coincide((String) r.get("dni"), (String) r.get("hash"))).orElse(false);
    }

    /** Estado de la cuenta para la ficha del alumno; null si no tiene. Nunca incluye la contraseña. */
    Map<String, Object> estado(UUID alumnoId) {
        return db.one("""
                SELECT u.login AS usuario, u.activo,
                       (SELECT max(fecha) FROM bitacora b WHERE b.usuario_id = u.id AND b.accion = 'LOGIN') AS "ultimoIngreso"
                  FROM usuario u WHERE u.alumno_id = :a
                """, Db.p("a", alumnoId)).map(r -> {
                    Map<String, Object> out = new LinkedHashMap<>(r);
                    out.put("claveEsDocumento", usaDocumento(alumnoId));
                    return out;
                }).orElse(null);
    }
}
