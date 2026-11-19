package pe.academiafuturo.siga.dto;

import java.util.UUID;
import pe.academiafuturo.siga.entity.Grupo;

public record GrupoResponse(UUID id, UUID sedeId, UUID periodoId, UUID cicloId,
                            String codigo, String nombre) {
    public static GrupoResponse from(Grupo grupo) {
        return new GrupoResponse(grupo.getId(), grupo.getSede().getId(), grupo.getPeriodo().getId(),
                grupo.getCiclo().getId(), grupo.getCodigo(), grupo.getNombre());
    }
}
