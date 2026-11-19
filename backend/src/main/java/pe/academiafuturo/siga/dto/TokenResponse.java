package pe.academiafuturo.siga.dto;

public record TokenResponse(String accessToken, String tokenType, int expiresIn) {}