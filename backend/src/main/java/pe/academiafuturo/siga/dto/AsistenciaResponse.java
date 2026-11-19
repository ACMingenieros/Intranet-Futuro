package pe.academiafuturo.siga.dto;

import java.time.Instant;
import java.util.UUID;
import pe.academiafuturo.siga.entity.Asistencia;

public record AsistenciaResponse(UUID id, UUID matriculaId, String estado, Instant registradaEn) {
    public static AsistenciaResponse from(Asistencia asistencia) {
        return new AsistenciaResponse(asistencia.getId(), asistencia.getMatricula().getId(),
                asistencia.getEstado(), asistencia.getRegistradaEn());
    }
}
