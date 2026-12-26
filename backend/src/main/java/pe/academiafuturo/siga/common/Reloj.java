package pe.academiafuturo.siga.common;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Fecha y hora oficiales del sistema, siempre en la zona de la academia. */
@Component
public class Reloj {
    private final Clock clock;

    public Reloj(@Value("${siga.zona}") String zone) {
        this.clock = Clock.system(ZoneId.of(zone));
    }

    public ZoneId zona() {
        return clock.getZone();
    }

    public LocalDate hoy() {
        return LocalDate.now(clock);
    }

    public LocalTime hora() {
        return LocalTime.now(clock).truncatedTo(ChronoUnit.SECONDS);
    }

    /** Rechaza fechas que solo pueden ser un error al escribir, como el año 0206 o 999999. */
    public void razonable(LocalDate fecha, String mensaje) {
        if (fecha.getYear() < 2000 || fecha.isAfter(hoy().plusYears(5))) throw ApiException.bad(mensaje);
    }

    public OffsetDateTime ahora() {
        return OffsetDateTime.now(clock);
    }
}
