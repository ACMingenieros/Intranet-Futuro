package pe.academiafuturo.siga.security;

import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Map;
import java.util.stream.Collectors;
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

    /**
     * Contraseña inicial del portal del alumno: su número de documento. Un pasaporte puede tener menos de
     * 8 caracteres, por eso no se exige el mínimo; la contraseña que elija después sí lo cumple.
     */
    public String cifrarDocumento(String documento) {
        if (documento == null || documento.isBlank()) throw ApiException.bad("El alumno no tiene documento");
        return encoder.encode(documento);
    }

    /** Cifra varios documentos a la vez, usando todos los núcleos: uno por uno, 1000 alumnos tardan más de un minuto. */
    public Map<String, String> cifrarDocumentos(Collection<String> documentos) {
        return documentos.parallelStream().distinct()
                .collect(Collectors.toConcurrentMap(d -> d, this::cifrarDocumento));
    }

    public boolean coincide(String clave, String hash) {
        return clave != null && bytes(clave) <= 72 && encoder.matches(clave, hash);
    }

    private static int bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8).length;
    }
}
