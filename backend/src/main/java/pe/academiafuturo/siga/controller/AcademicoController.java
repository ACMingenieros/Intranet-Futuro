package pe.academiafuturo.siga.controller;

import java.util.UUID;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import pe.academiafuturo.siga.dto.*;
import pe.academiafuturo.siga.service.AcademicoService;

@RestController
public class AcademicoController {
    private final AcademicoService service;

    public AcademicoController(AcademicoService service) { this.service = service; }

    @PostMapping("/api/personas")
    @ResponseStatus(HttpStatus.CREATED)
    public PersonaResponse crearPersona(@Valid @RequestBody CrearPersonaRequest request,
                                       @AuthenticationPrincipal Jwt jwt) {
        return service.crearPersona(request, UUID.fromString(jwt.getSubject()));
    }

    @PostMapping("/api/estudiantes/{estudianteId}/apoderados/{apoderadoId}")
    @ResponseStatus(HttpStatus.CREATED)
    public void vincularFamilia(@PathVariable UUID estudianteId, @PathVariable UUID apoderadoId,
                                @AuthenticationPrincipal Jwt jwt) {
        service.vincularFamilia(estudianteId, apoderadoId, UUID.fromString(jwt.getSubject()));
    }

    @DeleteMapping("/api/estudiantes/{estudianteId}/apoderados/{apoderadoId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revocarFamilia(@PathVariable UUID estudianteId, @PathVariable UUID apoderadoId,
                               @AuthenticationPrincipal Jwt jwt) {
        service.revocarFamilia(estudianteId, apoderadoId, UUID.fromString(jwt.getSubject()));
    }

    @PostMapping("/api/periodos")
    @ResponseStatus(HttpStatus.CREATED)
    public CatalogoResponse crearPeriodo(@Valid @RequestBody CrearCatalogoRequest request,
                                         @AuthenticationPrincipal Jwt jwt) {
        return service.crearPeriodo(request, UUID.fromString(jwt.getSubject()));
    }

    @PostMapping("/api/ciclos")
    @ResponseStatus(HttpStatus.CREATED)
    public CatalogoResponse crearCiclo(@Valid @RequestBody CrearCatalogoRequest request,
                                       @AuthenticationPrincipal Jwt jwt) {
        return service.crearCiclo(request, UUID.fromString(jwt.getSubject()));
    }

    @PostMapping("/api/matriculas")
    @ResponseStatus(HttpStatus.CREATED)
    public MatriculaResponse matricular(@Valid @RequestBody CrearMatriculaRequest request,
                                        @AuthenticationPrincipal Jwt jwt) {
        return service.matricular(request, UUID.fromString(jwt.getSubject()));
    }
}
