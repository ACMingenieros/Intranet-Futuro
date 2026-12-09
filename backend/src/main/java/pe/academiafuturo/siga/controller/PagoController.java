package pe.academiafuturo.siga.controller;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import pe.academiafuturo.siga.service.PagoService;

@RestController
@RequestMapping("/api/pagos")
@PreAuthorize("hasAuthority('PAGOS_VER')")
public class PagoController {
    private final PagoService pagos;

    public PagoController(PagoService pagos) {
        this.pagos = pagos;
    }

    public record Motivo(String motivo, Boolean anular) {
    }

    @GetMapping
    public List<Map<String, Object>> cargos() {
        pagos.generar();
        return pagos.cargos();
    }

    @GetMapping("/avisos")
    public Map<String, Object> avisos() {
        pagos.generar();
        return pagos.avisos();
    }

    @GetMapping("/ajustes")
    public Map<String, Object> ajustes() {
        return pagos.ajustes();
    }

    @PutMapping("/ajustes")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('PAGOS_CONFIGURAR')")
    public void guardarAjustes(@RequestBody PagoService.Ajustes body) {
        pagos.guardarAjustes(body);
        pagos.generar();
    }

    @PostMapping("/cargos")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('PAGOS_GESTIONAR')")
    public Map<String, UUID> crear(@RequestBody PagoService.Cargo body) {
        return Map.of("id", pagos.crearCargo(body));
    }

    @PutMapping("/cargos/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('PAGOS_GESTIONAR')")
    public void editar(@PathVariable UUID id, @RequestBody PagoService.Cargo body) {
        pagos.editarCargo(id, body);
    }

    @PostMapping("/cargos/{id}/anulacion")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('PAGOS_ANULAR')")
    public void anular(@PathVariable UUID id, @RequestBody Motivo body) {
        pagos.anularCargo(id, body.anular() == null || body.anular(), body.motivo());
    }

    @GetMapping("/cargos/{id}/pagos")
    public List<Map<String, Object>> pagosDe(@PathVariable UUID id) {
        return pagos.pagosDe(id);
    }

    @PostMapping("/cargos/{id}/pagos")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('PAGOS_GESTIONAR')")
    public Map<String, UUID> pagar(@PathVariable UUID id, @RequestBody PagoService.Pago body) {
        return Map.of("id", pagos.pagar(id, body));
    }

    @PostMapping("/recibos/{id}/anulacion")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('PAGOS_ANULAR')")
    public void anularPago(@PathVariable UUID id, @RequestBody Motivo body) {
        pagos.anularPago(id, body.motivo());
    }
}
