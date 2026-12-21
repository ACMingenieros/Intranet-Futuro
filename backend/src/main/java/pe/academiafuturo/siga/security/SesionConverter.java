package pe.academiafuturo.siga.security;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.stereotype.Component;
import pe.academiafuturo.siga.common.Db;

/**
 * El token solo identifica la sesión. Tipo de cuenta, rol, permisos, aulas y modo panel se leen de la base
 * en cada solicitud, así una cuenta desactivada, un rol editado o un panel abierto surten efecto al instante.
 */
@Component
public class SesionConverter implements Converter<Jwt, AbstractAuthenticationToken> {
    private final Db db;

    public SesionConverter(Db db) {
        this.db = db;
    }

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        UUID sesionId = uuid(jwt.getClaimAsString("sid"));
        Map<String, Object> row = db.one("""
                SELECT u.id, u.login, u.nombre, u.rol_id, r.nombre AS rol, coalesce(r.superadmin, FALSE) AS superadmin,
                       u.alumno_id, u.debe_cambiar_clave AS cambiar,
                       s.panel_aulas AS panel,
                       coalesce(s.panel_ultimo < now() - interval '15 minutes', TRUE) AS inactivo
                  FROM sesion_renovacion s JOIN usuario u ON u.id = s.usuario_id LEFT JOIN rol r ON r.id = u.rol_id
                 WHERE s.id = :sid AND s.revocado_en IS NULL AND s.vence_en > now() AND u.activo
                """, Db.p("sid", sesionId))
                .orElseThrow(() -> new InvalidBearerTokenException("Sesion terminada"));
        UUID userId = (UUID) row.get("id");
        Set<UUID> aulas = db.list("""
                SELECT ua.aula_id AS id FROM usuario_aula ua JOIN aula a ON a.id = ua.aula_id
                 WHERE ua.usuario_id = :id AND a.activa
                """, Db.p("id", userId)).stream().map(r -> (UUID) r.get("id"))
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Set<UUID> panel = new HashSet<>();
        String stored = (String) row.get("panel");
        if (stored != null) {
            // La sesión sigue en modo panel hasta que alguien escriba la contraseña: el tiempo sin uso
            // lo bloquea, nunca lo abre. Si le quitan todas las aulas, la sesión sigue en modo panel y no recupera permisos.
            Arrays.stream(stored.split(",")).map(UUID::fromString).forEach(panel::add);
        }
        boolean superadmin = (Boolean) row.get("superadmin");
        Set<Permiso> concedidos = EnumSet.noneOf(Permiso.class);
        if (superadmin) {
            concedidos.addAll(UsuarioActual.deSuperadmin());
        } else if (row.get("rol_id") != null) {
            // Permisos del rol más los adicionales de la persona.
            db.list("""
                    SELECT permiso FROM rol_permiso WHERE rol_id = :rol
                    UNION SELECT permiso FROM usuario_permiso WHERE usuario_id = :id
                    """, Db.p("rol", row.get("rol_id"), "id", userId))
                    .forEach(r -> permiso((String) r.get("permiso")).ifPresent(concedidos::add));
        }
        String rol = row.get("alumno_id") != null ? "Alumno" : (String) row.get("rol");
        UsuarioActual user = new UsuarioActual(userId, (String) row.get("login"), (String) row.get("nombre"), rol,
                superadmin, (UUID) row.get("alumno_id"), sesionId, (Boolean) row.get("cambiar"), aulas, panel,
                (Boolean) row.get("inactivo"), concedidos);
        return new Autenticacion(user, jwt);
    }

    /** Un código que ya no existe en el catálogo se ignora en lugar de romper la sesión. */
    static Optional<Permiso> permiso(String code) {
        try {
            Permiso p = Permiso.valueOf(code);
            return p.asignable() ? Optional.of(p) : Optional.empty();
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private static UUID uuid(String value) {
        try {
            return UUID.fromString(value);
        } catch (RuntimeException e) {
            throw new InvalidBearerTokenException("Token incompleto");
        }
    }

    private static final class Autenticacion extends AbstractAuthenticationToken {
        private final transient UsuarioActual user;
        private final transient Jwt jwt;

        private Autenticacion(UsuarioActual user, Jwt jwt) {
            super(autoridades(user));
            this.user = user;
            this.jwt = jwt;
            setAuthenticated(true);
        }

        /**
         * Permisos más el tipo de cuenta: PERSONAL abre /api (el SIGA) y ALUMNO abre solo /api/portal.
         * Con contraseña temporal no recibe ninguno de los dos hasta cambiarla.
         */
        private static List<SimpleGrantedAuthority> autoridades(UsuarioActual user) {
            List<SimpleGrantedAuthority> out = new ArrayList<>();
            user.permisos().forEach(p -> out.add(new SimpleGrantedAuthority(p.name())));
            if (!user.debeCambiarClave()) out.add(new SimpleGrantedAuthority(user.esAlumno() ? "ALUMNO" : "PERSONAL"));
            if (user.superadmin() && !user.debeCambiarClave() && !user.enPanel()) out.add(new SimpleGrantedAuthority("SUPERADMIN"));
            return out;
        }

        @Override
        public Object getCredentials() {
            return jwt;
        }

        @Override
        public Object getPrincipal() {
            return user;
        }
    }
}
