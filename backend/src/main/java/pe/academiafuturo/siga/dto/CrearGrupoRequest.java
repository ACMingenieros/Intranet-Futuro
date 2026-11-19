package pe.academiafuturo.siga.dto;

import java.util.UUID;
import jakarta.validation.constraints.*;

public record CrearGrupoRequest(@NotNull UUID sedeId, @NotNull UUID periodoId, @NotNull UUID cicloId,
                                @NotBlank @Size(max = 30) String codigo,
                                @NotBlank @Size(max = 120) String nombre) {}
