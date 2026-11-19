package pe.academiafuturo.siga.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CrearCatalogoRequest(@NotBlank @Size(max = 30) String codigo,
                                   @NotBlank @Size(max = 120) String nombre) {}
