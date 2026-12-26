package pe.academiafuturo.siga.controller;

import java.time.LocalDate;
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
    public HorarioController(HorarioService horarios) { this.horarios = horarios; }

    @GetMapping
    @PreAuthorize("hasAuthority('AULAS_VER')")
    public List<Map<String, Object>> calendario(@RequestParam(required = false) LocalDate desde,
            @RequestParam(required = false) LocalDate hasta, @RequestParam(required = false) UUID aulaId) {
        return horarios.calendario(desde, hasta, aulaId);
    }
    @GetMapping("/aulas") @PreAuthorize("hasAuthority('AULAS_VER')")
    public List<Map<String, Object>> aulas() { return horarios.aulas(); }
    @PostMapping("/clases") @ResponseStatus(HttpStatus.CREATED) @PreAuthorize("hasAuthority('HORARIOS_GESTIONAR')")
    public void crearClase(@RequestBody HorarioService.Clase body) { horarios.crearClase(body); }
    @GetMapping("/clases") @PreAuthorize("hasAuthority('AULAS_VER')")
    public List<Map<String, Object>> clases(@RequestParam(required = false) UUID aulaId) { return horarios.clases(aulaId); }
    @PutMapping("/clases/fin") @ResponseStatus(HttpStatus.NO_CONTENT) @PreAuthorize("hasAuthority('HORARIOS_GESTIONAR')")
    public void cambiarFin(@RequestBody HorarioService.CambiarFin body) { horarios.cambiarFin(body); }
    @PostMapping("/clases/eliminar") @PreAuthorize("hasAuthority('HORARIOS_GESTIONAR')")
    public HorarioService.ResultadoEliminar eliminar(@RequestBody HorarioService.Seleccion body) { return horarios.eliminar(body); }
    @PostMapping("/sin-clases") @ResponseStatus(HttpStatus.CREATED) @PreAuthorize("hasAuthority('HORARIOS_GESTIONAR')")
    public HorarioService.ResultadoSinClase crearSinClase(@RequestBody HorarioService.SinClase body) { return horarios.crearSinClase(body); }
    @DeleteMapping("/sin-clases") @ResponseStatus(HttpStatus.NO_CONTENT) @PreAuthorize("hasAuthority('HORARIOS_GESTIONAR')")
    public void eliminarSinClase(@RequestParam UUID aulaId, @RequestParam LocalDate fecha) { horarios.eliminarSinClase(aulaId, fecha); }
}
