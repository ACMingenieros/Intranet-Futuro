package pe.academiafuturo.siga.controller;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import pe.academiafuturo.siga.service.PortalService;

/** Portal del alumno: solo consultas de sus propios datos. */
@RestController
@RequestMapping("/api/portal")
@PreAuthorize("hasAuthority('PORTAL_ALUMNO')")
public class PortalController {
    private final PortalService portal;

    public PortalController(PortalService portal) {
        this.portal = portal;
    }

    @GetMapping("/resumen")
    public Map<String, Object> resumen() {
        return portal.resumen();
    }

    @GetMapping("/asistencia")
    public Map<String, Object> asistencia(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                                          @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        return portal.asistencia(desde, hasta);
    }

    @GetMapping("/mataderos")
    public List<Map<String, Object>> mataderos() {
        return portal.mataderos();
    }

    @GetMapping("/mataderos/{id}")
    public Map<String, Object> matadero(@PathVariable UUID id) {
        return portal.matadero(id);
    }

    @GetMapping("/ranking")
    public Map<String, Object> ranking() {
        return portal.ranking();
    }
}
