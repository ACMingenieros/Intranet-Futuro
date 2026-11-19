package pe.academiafuturo.siga.dto;

import java.util.UUID;

public record ListaItemResponse(UUID matriculaId, UUID estudianteId, String nombres,
                                String apellidos, String estado) {}
