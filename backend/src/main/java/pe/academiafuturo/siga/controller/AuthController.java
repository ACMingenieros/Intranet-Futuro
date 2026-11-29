package pe.academiafuturo.siga.controller;

import java.net.URI;
import java.time.Duration;
import java.util.Map;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.web.bind.annotation.*;
import pe.academiafuturo.siga.common.ApiException;
import pe.academiafuturo.siga.service.AuthService;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private static final String COOKIE = "siga_refresh";
    private final AuthService auth;
    private final String extraOrigin;
    private final boolean secureCookie;

    public AuthController(AuthService auth, @Value("${siga.frontend-origin}") String extraOrigin,
                          @Value("${siga.refresh.secure-cookie:false}") boolean secureCookie) {
        this.auth = auth;
        this.extraOrigin = extraOrigin;
        this.secureCookie = secureCookie;
    }

    public record Login(String login, String clave) {
    }

    public record CambioClave(String actual, String nueva) {
    }

    public record Acceso(String accessToken, int expiresIn) {
    }

    @PostMapping("/login")
    public Acceso login(@RequestBody Login body, HttpServletRequest request, HttpServletResponse response) {
        checkOrigin(request);
        return respond(auth.login(body.login(), body.clave()), response);
    }

    @PostMapping("/refresh")
    public Acceso refresh(@CookieValue(name = COOKIE, required = false) String token,
                          HttpServletRequest request, HttpServletResponse response) {
        checkOrigin(request);
        if (token == null || token.isBlank()) throw new ApiException(HttpStatus.UNAUTHORIZED, "Inicia sesión");
        return respond(auth.renovar(token), response);
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@CookieValue(name = COOKIE, required = false) String token,
                       HttpServletRequest request, HttpServletResponse response) {
        checkOrigin(request);
        if (token != null && !token.isBlank()) auth.salir(token);
        cookie(response, "", Duration.ZERO);
    }

    @GetMapping("/me")
    public Map<String, Object> me() {
        return auth.perfil();
    }

    @PostMapping("/clave")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void clave(@RequestBody CambioClave body) {
        auth.cambiarClave(body.actual(), body.nueva());
    }

    private Acceso respond(AuthService.Tokens tokens, HttpServletResponse response) {
        if (tokens.refreshToken() != null) cookie(response, tokens.refreshToken(), Duration.ofDays(7));
        return new Acceso(tokens.accessToken(), tokens.expiresIn());
    }

    /** El navegador envía Origin en todo POST: debe ser la propia aplicación. */
    private void checkOrigin(HttpServletRequest request) {
        String origin = request.getHeader(HttpHeaders.ORIGIN);
        if (origin != null) {
            if (origin.equals(extraOrigin)) return;
            String host = request.getHeader(HttpHeaders.HOST);
            try {
                if (host != null && host.equalsIgnoreCase(URI.create(origin).getAuthority())) return;
            } catch (IllegalArgumentException e) {
                // origen mal formado: se rechaza abajo
            }
        }
        throw ApiException.forbidden("Origen no permitido");
    }

    private void cookie(HttpServletResponse response, String value, Duration age) {
        response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from(COOKIE, value)
                .httpOnly(true).secure(secureCookie).sameSite("Strict")
                .path("/api/auth").maxAge(age).build().toString());
    }
}
