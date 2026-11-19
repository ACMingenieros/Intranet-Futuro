package pe.academiafuturo.siga.dto;

import java.util.Set;
import java.util.UUID;
import jakarta.validation.constraints.NotNull;

public record CerrarListaRequest(@NotNull Set<UUID> faltas) {}
