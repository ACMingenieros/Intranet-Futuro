package pe.academiafuturo.siga.security;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import pe.academiafuturo.siga.common.ApiException;

/** Freno a las pruebas de contraseña: 5 fallos bloquean 5 minutos (en memoria). */
@Component
public class Intentos {
    private static final int MAXIMO = 5;
    private static final Duration BLOQUEO = Duration.ofMinutes(5);
    private final Map<String, Estado> estados = new ConcurrentHashMap<>();

    private record Estado(int fallos, Instant ultimo) {
    }

    public void verificar(String key) {
        Estado e = estados.get(key);
        if (e == null) return;
        Instant libre = e.ultimo().plus(BLOQUEO);
        if (Instant.now().isAfter(libre)) {
            estados.remove(key);
        } else if (e.fallos() >= MAXIMO) {
            long minutes = Math.max(1, Duration.between(Instant.now(), libre).toMinutes() + 1);
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS,
                    "Demasiados intentos fallidos. Espera " + minutes + " minuto(s).");
        }
    }

    public void fallo(String key) {
        if (estados.size() > 5000) estados.values().removeIf(e -> Instant.now().isAfter(e.ultimo().plus(BLOQUEO)));
        estados.merge(key, new Estado(1, Instant.now()), (old, next) -> new Estado(old.fallos() + 1, Instant.now()));
    }

    public void exito(String key) {
        estados.remove(key);
    }
}
