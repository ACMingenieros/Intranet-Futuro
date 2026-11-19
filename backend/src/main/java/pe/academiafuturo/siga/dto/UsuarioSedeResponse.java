package pe.academiafuturo.siga.dto;

import java.time.Instant;
import java.util.UUID;
import pe.academiafuturo.siga.entity.UsuarioSede;

public record UsuarioSedeResponse(UUID id, UUID sedeId, Instant asignadoEn, Instant revocadoEn,
                                  UUID asignadoPor, UUID revocadoPor) {
    public static UsuarioSedeResponse from(UsuarioSede assignment) {
        return new UsuarioSedeResponse(assignment.getId(), assignment.getSede().getId(),
                assignment.getAsignadoEn(), assignment.getRevocadoEn(),
                assignment.getAsignadoPor() == null ? null : assignment.getAsignadoPor().getId(),
                assignment.getRevocadoPor() == null ? null : assignment.getRevocadoPor().getId());
    }
}
