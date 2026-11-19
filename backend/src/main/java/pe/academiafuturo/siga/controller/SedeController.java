package pe.academiafuturo.siga.controller;

import java.util.List;
import java.util.UUID;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import pe.academiafuturo.siga.dto.CrearSedeRequest;
import pe.academiafuturo.siga.dto.SedeResponse;
import pe.academiafuturo.siga.service.SedeService;

@RestController
@RequestMapping("/api/sedes")
public class SedeController {
    private final SedeService service;

    public SedeController(SedeService service) { this.service = service; }

    @GetMapping
    public List<SedeResponse> listar(@AuthenticationPrincipal Jwt jwt) {
        return service.listarAutorizadas(UUID.fromString(jwt.getSubject()))
                .stream().map(SedeResponse::from).toList();
    }

    @GetMapping("/{sedeId}")
    public SedeResponse buscar(@PathVariable UUID sedeId, @AuthenticationPrincipal Jwt jwt) {
        return SedeResponse.from(service.buscarAutorizada(UUID.fromString(jwt.getSubject()), sedeId));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SedeResponse crear(@Valid @RequestBody CrearSedeRequest request) {
        return SedeResponse.from(service.crear(request.codigo(), request.nombre()));
    }
}
