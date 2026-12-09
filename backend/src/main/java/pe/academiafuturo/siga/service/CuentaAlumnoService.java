package pe.academiafuturo.siga.service;

import java.security.SecureRandom;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.academiafuturo.siga.common.ApiException;
import pe.academiafuturo.siga.common.Auditoria;
import pe.academiafuturo.siga.common.Db;
import pe.academiafuturo.siga.security.Claves;

/**
 * Cuenta del portal del alumno: usuario = su número de documento; contraseña temporal aleatoria que se muestra
 * una sola vez a quien la genera y que el alumno debe cambiar al entrar.
 */
@Service
public class CuentaAlumnoService {
    /** Sin caracteres que se confunden al dictarlos o leerlos (0/O, 1/l/I). */
    private static final String LETRAS = "abcdefghijkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private final Db db;
    private final Claves claves;
    private final Auditoria bitacora;
    private final SecureRandom random = new SecureRandom();

    public CuentaAlumnoService(Db db, Claves claves, Auditoria bitacora) {
        this.db = db;
        this.claves = claves;
        this.bitacora = bitacora;
    }

    public record Acceso(UUID alumnoId, String alumno, String usuario, String clave) {
    }

    private String temporal() {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < 10; i++) out.append(LETRAS.charAt(random.nextInt(LETRAS.length())));
        return out.toString();
    }

    private static String login(String documento) {
        return documento.trim().toLowerCase();
    }

    private void libre(String login, UUID alumnoId) {
        if (db.count("SELECT count(*) FROM usuario WHERE lower(login) = :login AND alumno_id IS DISTINCT FROM :a",
                Db.p("login", login, "a", alumnoId)) > 0)
            throw ApiException.conflict("El usuario «" + login + "» ya lo usa otra cuenta del sistema. Cambia ese usuario del personal.");
    }

    /** Crea la cuenta, o le pone una contraseña temporal nueva si ya existe (y cierra sus sesiones). */
    @Transactional
    public Acceso generar(UUID alumnoId) {
        Map<String, Object> s = db.require("SELECT dni, nombres, apellidos FROM alumno WHERE id = :id",
                Db.p("id", alumnoId), "Alumno no encontrado");
        String nombre = s.get("nombres") + " " + s.get("apellidos");
        String login = login((String) s.get("dni"));
        libre(login, alumnoId);
        String clave = temporal();
        Optional<UUID> cuenta = db.one("SELECT id FROM usuario WHERE alumno_id = :a", Db.p("a", alumnoId))
                .map(r -> (UUID) r.get("id"));
        if (cuenta.isPresent()) {
            db.run("""
                    UPDATE usuario SET login = :login, nombre = :nombre, password_hash = :hash, debe_cambiar_clave = TRUE,
                           activo = TRUE WHERE id = :id
                    """, Db.p("login", login, "nombre", nombre, "hash", claves.cifrar(clave), "id", cuenta.get()));
            db.run("UPDATE sesion_renovacion SET revocado_en = now() WHERE usuario_id = :id AND revocado_en IS NULL",
                    Db.p("id", cuenta.get()));
            bitacora.registrar("CAMBIO_CLAVE", "usuario", cuenta.get(), "Restableció el acceso al portal de " + nombre);
        } else {
            UUID id = UUID.randomUUID();
            db.run("""
                    INSERT INTO usuario (id, login, nombre, password_hash, tipo, alumno_id, activo, debe_cambiar_clave)
                    VALUES (:id, :login, :nombre, :hash, 'ALUMNO', :a, TRUE, TRUE)
                    """, Db.p("id", id, "login", login, "nombre", nombre, "hash", claves.cifrar(clave), "a", alumnoId));
            bitacora.registrar("CREAR", "usuario", id, "Creó el acceso al portal de " + nombre + " (usuario " + login + ")");
        }
        return new Acceso(alumnoId, (String) s.get("apellidos") + ", " + s.get("nombres"), login, clave);
    }

    /** Accesos para todos los alumnos que aún no tienen cuenta (por ejemplo, los registrados antes del portal). */
    @Transactional
    public List<Acceso> generarFaltantes() {
        List<Acceso> out = new ArrayList<>();
        for (Map<String, Object> r : db.list("""
                SELECT s.id FROM alumno s WHERE s.estado <> 'RETIRADA'
                   AND NOT EXISTS (SELECT 1 FROM usuario u WHERE u.alumno_id = s.id)
                 ORDER BY s.apellidos, s.nombres
                """))
            out.add(generar((UUID) r.get("id")));
        return out;
    }

    /** Si cambia el documento del alumno, cambia también su usuario. */
    void sincronizar(UUID alumnoId, String documento) {
        String login = login(documento);
        libre(login, alumnoId);
        db.run("UPDATE usuario SET login = :login WHERE alumno_id = :a", Db.p("login", login, "a", alumnoId));
    }

    /** Estado de la cuenta para la ficha del alumno; null si no tiene. */
    Map<String, Object> estado(UUID alumnoId) {
        return db.one("""
                SELECT u.login AS usuario, u.activo, u.debe_cambiar_clave AS "debeCambiarClave",
                       (SELECT max(fecha) FROM bitacora b WHERE b.usuario_id = u.id AND b.accion = 'LOGIN') AS "ultimoIngreso"
                  FROM usuario u WHERE u.alumno_id = :a
                """, Db.p("a", alumnoId)).orElse(null);
    }
}
