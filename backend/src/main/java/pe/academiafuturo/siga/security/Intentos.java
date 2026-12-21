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

    /**
     * Cuenta el intento antes de revisar la contraseña y en un solo paso: así muchas solicitudes a la vez
     * no pasan todas el control mientras el contador sigue en cero. Si acierta, exito() lo borra.
     */
    public void reservar(String key) {
        if (estados.size() > 5000) estados.values().removeIf(e -> Instant.now().isAfter(e.ultimo().plus(BLOQUEO)));
        estados.compute(key, (k, e) -> {
            Instant now = Instant.now();
            if (e == null || now.isAfter(e.ultimo().plus(BLOQUEO))) return new Estado(1, now);
            if (e.fallos() >= MAXIMO) {
                long minutes = Math.max(1, Duration.between(now, e.ultimo().plus(BLOQUEO)).toMinutes() + 1);
                throw new ApiException(HttpStatus.TOO_MANY_REQUESTS,
                        "Demasiados intentos fallidos. Espera " + minutes + " minuto(s).");
            }
            return new Estado(e.fallos() + 1, now);
        });
    }

    public void exito(String key) {
        estados.remove(key);
    }
}
