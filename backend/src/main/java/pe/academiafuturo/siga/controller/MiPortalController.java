package pe.academiafuturo.siga.controller;

import java.util.List;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import pe.academiafuturo.siga.dto.MatriculaResponse;
import pe.academiafuturo.siga.dto.PersonaResponse;
import pe.academiafuturo.siga.service.AcademicoService;

@RestController
public class MiPortalController {
    private final AcademicoService service;

    public MiPortalController(AcademicoService service) { this.service = service; }

    @GetMapping("/api/mi/estudiantes")
    public List<PersonaResponse> estudiantes(@AuthenticationPrincipal Jwt jwt) {
        return service.misEstudiantes(UUID.fromString(jwt.getSubject()));
    }

    @GetMapping("/api/mi/matriculas")
    public List<MatriculaResponse> matriculas(@AuthenticationPrincipal Jwt jwt) {
        return service.misMatriculas(UUID.fromString(jwt.getSubject()));
    }
}
