package pe.academiafuturo.siga.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record EscanearQrRequest(@NotBlank @Size(max = 256) String token) {}
