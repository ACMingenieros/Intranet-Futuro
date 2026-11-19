package pe.academiafuturo.siga.controller;

import java.util.List;
import java.util.UUID;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import pe.academiafuturo.siga.dto.CrearUsuarioRequest;
import pe.academiafuturo.siga.dto.UsuarioResponse;
import pe.academiafuturo.siga.dto.UsuarioSedeResponse;
import pe.academiafuturo.siga.service.UsuarioService;

@RestController
@RequestMapping("/api/usuarios")
public class UsuarioController {
    private final UsuarioService service;

    public UsuarioController(UsuarioService service) { this.service = service; }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UsuarioResponse crear(@Valid @RequestBody CrearUsuarioRequest request,
                                 @AuthenticationPrincipal Jwt jwt) {
        return UsuarioResponse.from(service.crear(request.email(), request.password(), request.rol(),
                UUID.fromString(jwt.getSubject())));
    }

    @PutMapping("/{usuarioId}/persona/{personaId}")
    public UsuarioResponse vincularPersona(@PathVariable UUID usuarioId, @PathVariable UUID personaId,
                                          @AuthenticationPrincipal Jwt jwt) {
        return UsuarioResponse.from(service.vincularPersona(usuarioId, personaId,
                UUID.fromString(jwt.getSubject())));
    }

    @PostMapping("/{usuarioId}/sedes/{sedeId}")
    @ResponseStatus(HttpStatus.CREATED)
    public UsuarioSedeResponse asignar(@PathVariable UUID usuarioId, @PathVariable UUID sedeId,
                                      @AuthenticationPrincipal Jwt jwt) {
        return UsuarioSedeResponse.from(service.asignar(usuarioId, sedeId, UUID.fromString(jwt.getSubject())));
    }

    @DeleteMapping("/{usuarioId}/sedes/{sedeId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revocar(@PathVariable UUID usuarioId, @PathVariable UUID sedeId,
                        @AuthenticationPrincipal Jwt jwt) {
        service.revocar(usuarioId, sedeId, UUID.fromString(jwt.getSubject()));
    }

    @GetMapping("/{usuarioId}/sedes")
    public List<UsuarioSedeResponse> historial(@PathVariable UUID usuarioId) {
        return service.historial(usuarioId).stream().map(UsuarioSedeResponse::from).toList();
    }
}
