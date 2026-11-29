package pe.academiafuturo.siga.security;

import java.nio.charset.StandardCharsets;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import pe.academiafuturo.siga.common.ApiException;

@Component
public class Claves {
    private final PasswordEncoder encoder;

    public Claves(PasswordEncoder encoder) {
        this.encoder = encoder;
    }

    /** BCrypt solo admite 72 bytes. */
    public String cifrar(String clave) {
        if (clave == null || clave.length() < 8) throw ApiException.bad("La contraseña debe tener al menos 8 caracteres");
        if (bytes(clave) > 72) throw ApiException.bad("La contraseña es demasiado larga (máximo 72 bytes)");
        return encoder.encode(clave);
    }

    public boolean coincide(String clave, String hash) {
        return clave != null && bytes(clave) <= 72 && encoder.matches(clave, hash);
    }

    private static int bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8).length;
    }
}
