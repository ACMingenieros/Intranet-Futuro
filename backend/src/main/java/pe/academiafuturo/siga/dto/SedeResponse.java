package pe.academiafuturo.siga.dto;

import java.util.UUID;
import pe.academiafuturo.siga.entity.Sede;

public record SedeResponse(UUID id, String codigo, String nombre, boolean activo) {
    public static SedeResponse from(Sede sede) {
        return new SedeResponse(sede.getId(), sede.getCodigo(), sede.getNombre(), sede.isActivo());
    }
}