package pe.academiafuturo.siga.dto;

import java.util.UUID;
import pe.academiafuturo.siga.entity.Matricula;

public record MatriculaResponse(UUID id, UUID estudianteId, UUID periodoId, UUID cicloId,
                                UUID sedeId, UUID grupoId, String estado) {
    public static MatriculaResponse from(Matricula matricula) {
        return new MatriculaResponse(matricula.getId(), matricula.getEstudiante().getId(),
                matricula.getPeriodo().getId(), matricula.getCiclo().getId(),
                matricula.getSede().getId(), matricula.getGrupo() == null ? null : matricula.getGrupo().getId(),
                matricula.getEstado());
    }
}
