package pe.academiafuturo.siga.security;

import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import pe.academiafuturo.siga.common.ApiException;

public final class Actual {
    private Actual() {
    }

    public static Optional<UsuarioActual> opcional() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getPrincipal() instanceof UsuarioActual user ? Optional.of(user) : Optional.empty();
    }

    public static UsuarioActual usuario() {
        return opcional().orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Inicia sesión"));
    }
}
