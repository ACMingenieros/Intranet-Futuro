package pe.academiafuturo.siga.security;

import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Map;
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
 * El token solo identifica la sesión. Rol, permisos, aulas y modo panel se leen de la base
 * en cada solicitud, así una cuenta desactivada o un panel abierto surten efecto al instante.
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
                SELECT u.id, u.login, u.nombre, u.rol, u.debe_cambiar_clave AS cambiar,
                       CASE WHEN s.panel_ultimo IS NULL OR s.panel_ultimo < now() - interval '15 minutes'
                            THEN NULL ELSE s.panel_aulas END AS panel
                  FROM sesion_renovacion s JOIN usuario u ON u.id = s.usuario_id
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
            // Si le quitan todas las aulas, la sesión sigue en modo panel y no recupera permisos.
            Arrays.stream(stored.split(",")).map(UUID::fromString).forEach(panel::add);
        }
        Set<Permiso> extras = java.util.EnumSet.noneOf(Permiso.class);
        db.list("SELECT permiso FROM usuario_permiso WHERE usuario_id = :id", Db.p("id", userId))
                .forEach(r -> extras.add(Permiso.valueOf((String) r.get("permiso"))));
        UsuarioActual user = new UsuarioActual(userId, (String) row.get("login"), (String) row.get("nombre"),
                Rol.valueOf((String) row.get("rol")), sesionId, (Boolean) row.get("cambiar"), aulas, panel, extras);
        return new Autenticacion(user, jwt);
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
            super(user.permisos().stream().map(p -> new SimpleGrantedAuthority(p.name())).toList());
            this.user = user;
            this.jwt = jwt;
            setAuthenticated(true);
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
