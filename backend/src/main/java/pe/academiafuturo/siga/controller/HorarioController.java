package pe.academiafuturo.siga.controller;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import pe.academiafuturo.siga.service.HorarioService;

@RestController
@RequestMapping("/api/horarios")
public class HorarioController {
    private final HorarioService horarios;

    public HorarioController(HorarioService horarios) {
        this.horarios = horarios;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('AULAS_VER')")
    public List<Map<String, Object>> listar(@RequestParam(required = false) UUID aulaId) {
        return horarios.listar(aulaId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('HORARIOS_GESTIONAR')")
    public Map<String, Object> crear(@RequestBody HorarioService.Datos body) {
        return Map.of("id", horarios.crear(body));
    }

    @PutMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('HORARIOS_GESTIONAR')")
    public void editar(@PathVariable UUID id, @RequestBody HorarioService.Datos body) {
        horarios.editar(id, body);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('HORARIOS_GESTIONAR')")
    public void eliminar(@PathVariable UUID id) {
        horarios.eliminar(id);
    }
}
