package pe.academiafuturo.siga.dto;

import java.time.Instant;
import java.util.UUID;
import jakarta.validation.constraints.*;

public record CrearClaseRequest(@NotNull UUID grupoId, @NotNull Instant inicio, @NotNull Instant fin,
                                @Min(0) @Max(120) int toleranciaMinutos, @NotBlank String metodo) {}
