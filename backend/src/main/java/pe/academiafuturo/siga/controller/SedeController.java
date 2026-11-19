package pe.academiafuturo.siga.controller;

import java.util.List;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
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
    public List<SedeResponse> listar() {
        return service.listar().stream().map(SedeResponse::from).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SedeResponse crear(@Valid @RequestBody CrearSedeRequest request) {
        return SedeResponse.from(service.crear(request.codigo(), request.nombre()));
    }
}