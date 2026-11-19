package pe.academiafuturo.siga.service;

import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import pe.academiafuturo.siga.entity.Usuario;
import pe.academiafuturo.siga.repository.UsuarioRepository;

@Service
public class AuthService {
    private final UsuarioRepository users;
    private final PasswordEncoder passwords;
    private final JwtEncoder encoder;
    private final RefreshTokenService refreshTokens;

    public AuthService(UsuarioRepository users, PasswordEncoder passwords,
                       JwtEncoder encoder, RefreshTokenService refreshTokens) {
        this.users = users;
        this.passwords = passwords;
        this.encoder = encoder;
        this.refreshTokens = refreshTokens;
    }

    @Transactional
    public Tokens login(String email, String password) {
        Usuario user = users.findByEmailIgnoreCase(email.trim())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Credenciales invalidas"));
        if (!user.isActivo() || !passwords.matches(password, user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Credenciales invalidas");
        }
        return new Tokens(accessToken(user), refreshTokens.emitir(user));
    }

    @Transactional
    public Tokens renovar(String token) {
        RefreshTokenService.Renovacion renewal = refreshTokens.rotar(token);
        return new Tokens(accessToken(renewal.usuario()), renewal.token());
    }

    public void cerrarSesion(String token) {
        refreshTokens.revocar(token);
    }

    private String accessToken(Usuario user) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("siga-api")
                .subject(user.getId().toString())
                .issuedAt(now)
                .expiresAt(now.plusSeconds(900))
                .claim("scope", user.getRol())
                .claim("email", user.getEmail())
                .build();
        return encoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }

    public record Tokens(String accessToken, String refreshToken) {}
}