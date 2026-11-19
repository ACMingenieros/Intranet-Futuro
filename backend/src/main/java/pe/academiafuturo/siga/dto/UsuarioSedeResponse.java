package pe.academiafuturo.siga.dto;

import java.time.Instant;
import java.util.UUID;
import pe.academiafuturo.siga.entity.UsuarioSede;

public record UsuarioSedeResponse(UUID id, UUID sedeId, Instant asignadoEn, Instant revocadoEn) {
    public static UsuarioSedeResponse from(UsuarioSede assignment) {
        return new UsuarioSedeResponse(assignment.getId(), assignment.getSede().getId(),
                assignment.getAsignadoEn(), assignment.getRevocadoEn());
    }
}
