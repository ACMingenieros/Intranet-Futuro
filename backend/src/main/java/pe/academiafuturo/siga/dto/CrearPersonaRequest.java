package pe.academiafuturo.siga.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CrearPersonaRequest(
        @NotBlank @Size(max = 20) String dni,
        @NotBlank @Size(max = 120) String nombres,
        @NotBlank @Size(max = 120) String apellidos,
        @NotBlank String tipo) {}
