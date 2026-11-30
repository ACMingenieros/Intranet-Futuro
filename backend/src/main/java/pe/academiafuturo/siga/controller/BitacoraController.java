package pe.academiafuturo.siga.controller;

import java.util.Map;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import pe.academiafuturo.siga.service.BitacoraService;

@RestController
@RequestMapping("/api/bitacora")
public class BitacoraController {
    private final BitacoraService bitacora;

    public BitacoraController(BitacoraService bitacora) {
        this.bitacora = bitacora;
    }

    @GetMapping("/verificar")
    @PreAuthorize("hasAuthority('BITACORA')")
    public Map<String, Object> verificar() {
        return bitacora.verificar();
    }
}
