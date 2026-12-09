package pe.academiafuturo.siga.controller;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import pe.academiafuturo.siga.service.RolService;

/** Quien gestiona usuarios ve los roles para asignarlos; solo el superadministrador los crea y cambia. */
@RestController
@RequestMapping("/api/roles")
@PreAuthorize("hasAuthority('USUARIOS')")
public class RolController {
    private final RolService roles;

    public RolController(RolService roles) {
        this.roles = roles;
    }

    @GetMapping
    public List<Map<String, Object>> listar() {
        return roles.listar();
    }

    @GetMapping("/permisos")
    public List<Map<String, Object>> catalogo() {
        return roles.catalogo();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('SUPERADMIN')")
    public Map<String, UUID> crear(@RequestBody RolService.Datos body) {
        return Map.of("id", roles.guardar(null, body));
    }

    @PutMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('SUPERADMIN')")
    public void editar(@PathVariable UUID id, @RequestBody RolService.Datos body) {
        roles.guardar(id, body);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('SUPERADMIN')")
    public void eliminar(@PathVariable UUID id) {
        roles.eliminar(id);
    }
}
