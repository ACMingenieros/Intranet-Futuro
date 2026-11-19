package pe.academiafuturo.siga.dto;

import java.util.UUID;
import pe.academiafuturo.siga.entity.Usuario;

public record UsuarioResponse(UUID id, String email, String rol, boolean activo) {
    public static UsuarioResponse from(Usuario user) {
        return new UsuarioResponse(user.getId(), user.getEmail(), user.getRol(), user.isActivo());
    }
}
