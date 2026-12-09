package pe.academiafuturo.siga.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.academiafuturo.siga.common.ApiException;
import pe.academiafuturo.siga.common.Auditoria;
import pe.academiafuturo.siga.common.Db;
import pe.academiafuturo.siga.security.*;

@Service
public class AuthService {
    private static final int ACCESS_SECONDS = 900;
    private final Db db;
    private final Claves claves;
    private final JwtEncoder encoder;
    private final Intentos intentos;
    private final Auditoria bitacora;
    private final SecureRandom random = new SecureRandom();
    private final String hashSenuelo;

    public AuthService(Db db, Claves claves, JwtEncoder encoder, Intentos intentos, Auditoria bitacora) {
        this.db = db;
        this.claves = claves;
        this.encoder = encoder;
        this.intentos = intentos;
        this.bitacora = bitacora;
        this.hashSenuelo = claves.cifrar(UUID.randomUUID().toString());
    }

    /** refreshToken nulo significa que la cookie actual sigue vigente. */
    public record Tokens(String accessToken, String refreshToken, int expiresIn) {
    }

    // Sin transacción: el registro de un intento fallido debe quedar guardado.
    public Tokens login(String login, String clave) {
        String name = login == null ? "" : login.trim().toLowerCase();
        // El bloqueo va por usuario: detrás de nginx todas las conexiones llegan con la misma IP.
        String key = "login|" + name;
        intentos.verificar(key);
        Map<String, Object> user = db.one(
                """
                SELECT u.id, u.login, coalesce(r.nombre, 'Alumno') AS rol, u.activo, u.password_hash AS hash
                  FROM usuario u LEFT JOIN rol r ON r.id = u.rol_id WHERE lower(u.login) = :login
                """,
                Db.p("login", name)).orElse(null);
        // Se compara siempre contra un hash para no revelar qué usuarios existen.
        boolean ok = claves.coincide(clave, user == null ? hashSenuelo : (String) user.get("hash"));
        if (!ok || user == null || !(Boolean) user.get("activo")) {
            intentos.fallo(key);
            bitacora.registrarComo(null, name.isEmpty() ? "(vacío)" : name, null, "LOGIN_FALLIDO", "sesion", null,
                    "Intento de ingreso rechazado");
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Usuario o contraseña incorrectos");
        }
        intentos.exito(key);
        UUID userId = (UUID) user.get("id");
        UUID sesionId = UUID.randomUUID();
        String refresh = nuevoToken();
        db.run("INSERT INTO sesion_renovacion (id, usuario_id, token_hash, vence_en) VALUES (:id, :uid, :hash, now() + interval '7 days')",
                Db.p("id", sesionId, "uid", userId, "hash", hash(refresh)));
        bitacora.registrarComo(userId, (String) user.get("login"), (String) user.get("rol"), "LOGIN", "sesion",
                sesionId, "Ingresó al sistema");
        return new Tokens(accessToken(userId, sesionId), refresh, ACCESS_SECONDS);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public Tokens renovar(String token) {
        String digest = hash(token);
        Map<String, Object> session = db.one("""
                SELECT s.id, s.usuario_id AS uid, s.token_hash = :hash AS actual,
                       coalesce(s.rotado_en > now() - interval '30 seconds', FALSE) AS reciente
                  FROM sesion_renovacion s JOIN usuario u ON u.id = s.usuario_id
                 WHERE (s.token_hash = :hash OR s.token_anterior = :hash)
                   AND s.revocado_en IS NULL AND s.vence_en > now() AND u.activo
                   FOR UPDATE OF s
                """, Db.p("hash", digest)).orElseThrow(this::sesionInvalida);
        UUID sesionId = (UUID) session.get("id");
        String access = accessToken((UUID) session.get("uid"), sesionId);
        if (!(Boolean) session.get("actual")) {
            // Dos pestañas renovando a la vez: la segunda llega con el token recién reemplazado.
            if (!(Boolean) session.get("reciente")) {
                // Token ya reemplazado y reusado fuera de la ventana: se asume robo y se cierra la sesión.
                db.run("UPDATE sesion_renovacion SET revocado_en = now() WHERE id = :id", Db.p("id", sesionId));
                bitacora.registrarComo((UUID) session.get("uid"), "sistema", null, "SESION_REVOCADA", "sesion", sesionId,
                        "Reuso de un token de renovación ya rotado: sesión cerrada");
                throw sesionInvalida();
            }
            return new Tokens(access, null, ACCESS_SECONDS);
        }
        String next = nuevoToken();
        db.run("""
                UPDATE sesion_renovacion SET token_anterior = token_hash, token_hash = :next, rotado_en = now(),
                       vence_en = now() + interval '7 days' WHERE id = :id
                """, Db.p("next", hash(next), "id", sesionId));
        return new Tokens(access, next, ACCESS_SECONDS);
    }

    @Transactional
    public void salir(String token) {
        db.one("""
                SELECT s.id, u.id AS uid, u.login, coalesce(r.nombre, 'Alumno') AS rol
                  FROM sesion_renovacion s JOIN usuario u ON u.id = s.usuario_id LEFT JOIN rol r ON r.id = u.rol_id
                 WHERE s.token_hash = :hash AND s.revocado_en IS NULL
                """, Db.p("hash", hash(token))).ifPresent(s -> {
            db.run("UPDATE sesion_renovacion SET revocado_en = now() WHERE id = :id", Db.p("id", s.get("id")));
            bitacora.registrarComo((UUID) s.get("uid"), (String) s.get("login"), (String) s.get("rol"), "LOGOUT",
                    "sesion", s.get("id"), "Cerró sesión");
        });
    }

    public Map<String, Object> perfil() {
        UsuarioActual user = Actual.usuario();
        var aulas = db.list("""
                SELECT a.id, a.nombre FROM usuario_aula ua JOIN aula a ON a.id = ua.aula_id
                 WHERE ua.usuario_id = :id AND a.activa ORDER BY a.nombre
                """, Db.p("id", user.id()));
        Map<String, Object> academy = db.require("SELECT nombre_academia AS nombre FROM ajustes WHERE id = 1",
                Db.p(), "Faltan los ajustes");
        Map<String, Object> out = new java.util.LinkedHashMap<>();
        out.put("id", user.id());
        out.put("login", user.login());
        out.put("nombre", user.nombre());
        out.put("tipo", user.esAlumno() ? "ALUMNO" : "PERSONAL");
        out.put("rol", user.rol());
        out.put("superadmin", user.superadmin());
        out.put("permisos", user.permisos().stream().map(Enum::name).sorted().toList());
        out.put("debeCambiarClave", user.debeCambiarClave());
        out.put("enPanel", user.enPanel());
        out.put("aulas", aulas);
        out.put("panelAulas", List.copyOf(user.panelAulas()));
        out.put("academia", academy.get("nombre"));
        return out;
    }

    @Transactional
    public void cambiarClave(String actual, String nueva) {
        UsuarioActual user = Actual.usuario();
        if (user.enPanel()) throw ApiException.forbidden("Sal del panel de marcado para cambiar la contraseña");
        String key = "clave|" + user.id();
        intentos.verificar(key);
        String hash = (String) db.require("SELECT password_hash AS hash FROM usuario WHERE id = :id",
                Db.p("id", user.id()), "Usuario no encontrado").get("hash");
        if (!claves.coincide(actual, hash)) {
            intentos.fallo(key);
            throw ApiException.bad("La contraseña actual no es correcta");
        }
        if (actual.equals(nueva)) throw ApiException.bad("La contraseña nueva debe ser distinta de la actual");
        if (nueva != null && nueva.trim().equalsIgnoreCase(user.login()))
            throw ApiException.bad("La contraseña no puede ser igual a tu usuario ni a tu documento");
        intentos.exito(key);
        db.run("UPDATE usuario SET password_hash = :hash, debe_cambiar_clave = FALSE WHERE id = :id",
                Db.p("hash", claves.cifrar(nueva), "id", user.id()));
        db.run("UPDATE sesion_renovacion SET revocado_en = now() WHERE usuario_id = :id AND id <> :sid AND revocado_en IS NULL",
                Db.p("id", user.id(), "sid", user.sesionId()));
        bitacora.registrar("CAMBIO_CLAVE", "usuario", user.id(), "Cambió su contraseña");
    }

    private String accessToken(UUID userId, UUID sesionId) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("siga-api")
                .subject(userId.toString())
                .issuedAt(now)
                .expiresAt(now.plusSeconds(ACCESS_SECONDS))
                .claim("sid", sesionId.toString())
                .build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }

    private String nuevoToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible", e);
        }
    }

    private ApiException sesionInvalida() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "La sesión terminó. Vuelve a ingresar.");
    }
}
