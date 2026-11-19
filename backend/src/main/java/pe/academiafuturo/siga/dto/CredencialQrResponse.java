package pe.academiafuturo.siga.dto;

import java.util.UUID;

public record CredencialQrResponse(UUID id, UUID estudianteId, String token) {}
