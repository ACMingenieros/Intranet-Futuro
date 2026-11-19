package pe.academiafuturo.siga.dto;

import java.util.UUID;
import pe.academiafuturo.siga.entity.Usuario;

public record UsuarioResponse(UUID id, String email, String rol, boolean activo, UUID personaId) {
    public static UsuarioResponse from(Usuario user) {
        return new UsuarioResponse(user.getId(), user.getEmail(), user.getRol(), user.isActivo(),
                user.getPersona() == null ? null : user.getPersona().getId());
    }
}
