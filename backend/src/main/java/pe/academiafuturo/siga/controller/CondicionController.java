package pe.academiafuturo.siga.controller;

import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import pe.academiafuturo.siga.service.CondicionService;

@RestController
@RequestMapping("/api/condiciones")
public class CondicionController {
    private final CondicionService condiciones;

    public CondicionController(CondicionService condiciones) {
        this.condiciones = condiciones;
    }

    public record Nombre(String nombre) {
    }

    @GetMapping
    @PreAuthorize("hasAuthority('ALUMNOS_VER')")
    public List<String> listar() {
        return condiciones.listar();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('ALUMNOS_GESTIONAR')")
    public void crear(@RequestBody Nombre body) {
        condiciones.crear(body.nombre());
    }

    @PutMapping("/{nombre}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('ALUMNOS_GESTIONAR')")
    public void renombrar(@PathVariable String nombre, @RequestBody Nombre body) {
        condiciones.renombrar(nombre, body.nombre());
    }

    @DeleteMapping("/{nombre}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('ALUMNOS_GESTIONAR')")
    public void eliminar(@PathVariable String nombre) {
        condiciones.eliminar(nombre);
    }
}
