package pe.academiafuturo.siga.controller;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import pe.academiafuturo.siga.common.ApiException;
import pe.academiafuturo.siga.service.AsistenciaService;
import pe.academiafuturo.siga.service.FotoService;
import pe.academiafuturo.siga.service.PanelService;

@RestController
@RequestMapping("/api")
public class AsistenciaController {
    private final AsistenciaService asistencia;
    private final PanelService panel;

    public AsistenciaController(AsistenciaService asistencia, PanelService panel) {
        this.asistencia = asistencia;
        this.panel = panel;
    }

    public record Abrir(List<UUID> aulaIds, String clave) {
    }

    public record Salir(String clave) {
    }

    public record Marcar(String dni) {
    }

    public record Resolver(boolean aprobar) {
    }

    @PostMapping("/panel/abrir")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyAuthority('PANEL', 'PANEL_BLOQUEADO')")
    public void abrir(@RequestBody Abrir body) {
        panel.abrir(body.aulaIds(), body.clave());
    }

    @GetMapping("/panel/aulas")
    @PreAuthorize("hasAuthority('PANEL')")
    public List<Map<String, Object>> aulasPanel() {
        return panel.aulasHoy();
    }

    @GetMapping("/panel/estado")
    @PreAuthorize("hasAuthority('PANEL_ACTIVO')")
    public Map<String, Object> estado() {
        return panel.estado();
    }

    @PostMapping("/panel/marcar")
    @PreAuthorize("hasAuthority('PANEL_ACTIVO')")
    public PanelService.Marcado marcar(@RequestBody Marcar body) {
        return panel.marcar(body.dni());
    }

    @GetMapping(value = "/panel/foto/{alumnoId}", produces = MediaType.IMAGE_JPEG_VALUE)
    @PreAuthorize("hasAuthority('PANEL_ACTIVO')")
    public ResponseEntity<byte[]> fotoPanel(@PathVariable UUID alumnoId) {
        return panel.foto(alumnoId).map(FotoService::respuesta)
                .orElseThrow(() -> ApiException.notFound("El alumno no tiene foto"));
    }

    @PostMapping("/panel/salir")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyAuthority('PANEL_ACTIVO', 'PANEL_BLOQUEADO')")
    public void salir(@RequestBody Salir body) {
        panel.salir(body.clave());
    }

    @GetMapping("/asistencia")
    @PreAuthorize("hasAuthority('ASISTENCIA_VER')")
    public List<Map<String, Object>> dia(@RequestParam(required = false) LocalDate fecha,
                                         @RequestParam(required = false) UUID aulaId) {
        return asistencia.dia(fecha, aulaId);
    }

    @GetMapping("/asistencia/estado")
    @PreAuthorize("hasAuthority('ASISTENCIA_VER')")
    public Map<String, Object> estadoDia(@RequestParam(required = false) LocalDate fecha,
                                         @RequestParam(required = false) UUID aulaId) {
        return Map.of("hayClase", asistencia.hayClase(fecha, aulaId));
    }

    @GetMapping("/asistencia/resumen")
    @PreAuthorize("hasAuthority('ASISTENCIA_VER')")
    public List<Map<String, Object>> resumen(@RequestParam(required = false) LocalDate desde,
                                             @RequestParam(required = false) LocalDate hasta,
                                             @RequestParam(required = false) UUID aulaId) {
        return asistencia.resumen(desde, hasta, aulaId);
    }

    @PutMapping("/asistencia")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('ASISTENCIA_CORREGIR')")
    public void corregir(@RequestBody AsistenciaService.Correccion body) {
        asistencia.corregir(body);
    }

    @GetMapping("/justificaciones")
    @PreAuthorize("hasAuthority('ASISTENCIA_VER')")
    public List<Map<String, Object>> justificaciones() {
        return asistencia.justificaciones();
    }

    @PostMapping("/justificaciones")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('JUSTIFICACION_CREAR')")
    public void justificar(@RequestBody AsistenciaService.Justificar body) {
        asistencia.justificar(body);
    }

    @PostMapping("/justificaciones/{id}/resolver")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('JUSTIFICACION_RESOLVER')")
    public void resolver(@PathVariable UUID id, @RequestBody Resolver body) {
        asistencia.resolver(id, body.aprobar());
    }
}
