package pe.academiafuturo.siga.dto;

import java.time.Instant;
import java.util.UUID;
import pe.academiafuturo.siga.entity.Clase;

public record ClaseResponse(UUID id, UUID grupoId, Instant inicio, Instant fin, int toleranciaMinutos,
                            String metodo, String estado, UUID cerradaPor, Instant cerradaEn) {
    public static ClaseResponse from(Clase clase) {
        return new ClaseResponse(clase.getId(), clase.getGrupo().getId(), clase.getInicio(), clase.getFin(),
                clase.getToleranciaMinutos(), clase.getMetodo(), clase.getEstado(),
                clase.getCerradaPor() == null ? null : clase.getCerradaPor().getId(), clase.getCerradaEn());
    }
}
