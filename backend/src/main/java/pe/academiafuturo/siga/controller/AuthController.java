package pe.academiafuturo.siga.controller;

import java.time.Duration;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import pe.academiafuturo.siga.dto.LoginRequest;
import pe.academiafuturo.siga.dto.TokenResponse;
import pe.academiafuturo.siga.service.AuthService;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private static final String COOKIE_NAME = "siga_refresh";
    private final AuthService auth;
    private final String frontendOrigin;
    private final boolean secureCookie;

    public AuthController(AuthService auth,
            @Value("${siga.frontend-origin}") String frontendOrigin,
            @Value("${siga.refresh.secure-cookie:false}") boolean secureCookie) {
        this.auth = auth;
        this.frontendOrigin = frontendOrigin;
        this.secureCookie = secureCookie;
    }

    @PostMapping("/login")
    public TokenResponse login(@Valid @RequestBody LoginRequest request, HttpServletResponse response) {
        AuthService.Tokens tokens = auth.login(request.email(), request.password());
        setCookie(response, tokens.refreshToken(), Duration.ofDays(7));
        return new TokenResponse(tokens.accessToken(), "Bearer", 900);
    }

    @PostMapping("/refresh")
    public TokenResponse refresh(
            @CookieValue(name = COOKIE_NAME, required = false) String token,
            @RequestHeader(value = "Origin", required = false) String origin,
            HttpServletResponse response) {
        checkOrigin(origin);
        if (token == null || token.isBlank()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        AuthService.Tokens tokens = auth.renovar(token);
        setCookie(response, tokens.refreshToken(), Duration.ofDays(7));
        return new TokenResponse(tokens.accessToken(), "Bearer", 900);
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(
            @CookieValue(name = COOKIE_NAME, required = false) String token,
            @RequestHeader(value = "Origin", required = false) String origin,
            HttpServletResponse response) {
        checkOrigin(origin);
        if (token != null && !token.isBlank()) auth.cerrarSesion(token);
        setCookie(response, "", Duration.ZERO);
    }

    private void checkOrigin(String origin) {
        if (!frontendOrigin.equals(origin)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }

    private void setCookie(HttpServletResponse response, String value, Duration age) {
        ResponseCookie cookie = ResponseCookie.from(COOKIE_NAME, value)
                .httpOnly(true).secure(secureCookie).sameSite("Strict")
                .path("/api/auth").maxAge(age).build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }
}