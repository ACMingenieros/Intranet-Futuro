package pe.academiafuturo.siga.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import pe.academiafuturo.siga.entity.SesionRenovacion;
import pe.academiafuturo.siga.entity.Usuario;
import pe.academiafuturo.siga.repository.SesionRenovacionRepository;

@Service
public class RefreshTokenService {
    private final SesionRenovacionRepository sessions;
    private final SecureRandom random = new SecureRandom();

    public RefreshTokenService(SesionRenovacionRepository sessions) {
        this.sessions = sessions;
    }

    @Transactional
    public String emitir(Usuario user) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        sessions.save(new SesionRenovacion(user, hash(token), Instant.now().plus(7, ChronoUnit.DAYS)));
        return token;
    }

    @Transactional
    public Renovacion rotar(String token) {
        SesionRenovacion session = sessions.findByTokenHash(hash(token))
                .orElseThrow(this::invalidToken);
        Instant now = Instant.now();
        if (!session.vigente(now)) throw invalidToken();
        session.revocar(now);
        return new Renovacion(session.getUsuario(), emitir(session.getUsuario()));
    }

    @Transactional
    public void revocar(String token) {
        sessions.findByTokenHash(hash(token))
                .ifPresent(session -> session.revocar(Instant.now()));
    }

    private String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.US_ASCII));
            return HexFormat.of().formatHex(digest);
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private ResponseStatusException invalidToken() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sesion invalida");
    }

    public record Renovacion(Usuario usuario, String token) {}
}