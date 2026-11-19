package pe.academiafuturo.siga.dto;

import java.util.UUID;
import pe.academiafuturo.siga.entity.Persona;

public record PersonaResponse(UUID id, String dni, String nombres, String apellidos, String tipo, UUID perfilId) {
    public static PersonaResponse from(Persona persona, String tipo, UUID perfilId) {
        return new PersonaResponse(persona.getId(), persona.getDni(), persona.getNombres(),
                persona.getApellidos(), tipo, perfilId);
    }
}
