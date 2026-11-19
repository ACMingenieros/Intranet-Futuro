package pe.academiafuturo.siga.dto;

import java.util.UUID;
import jakarta.validation.constraints.NotNull;

public record CrearMatriculaRequest(@NotNull UUID estudianteId, @NotNull UUID periodoId,
                                   @NotNull UUID cicloId, @NotNull UUID sedeId) {}
