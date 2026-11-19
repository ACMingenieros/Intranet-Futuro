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
        var sedes = "ADMIN".equals(jwt.getClaimAsString("scope"))
                ? service.listar()
                : service.listarAutorizadas(UUID.fromString(jwt.getSubject()));
        return sedes.stream().map(SedeResponse::from).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SedeResponse crear(@Valid @RequestBody CrearSedeRequest request) {
        return SedeResponse.from(service.crear(request.codigo(), request.nombre()));
    }
}
