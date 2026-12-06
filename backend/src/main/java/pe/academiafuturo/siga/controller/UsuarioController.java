package pe.academiafuturo.siga.controller;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import pe.academiafuturo.siga.service.UsuarioService;

@RestController
@RequestMapping("/api/usuarios")
@PreAuthorize("hasAuthority('USUARIOS')")
public class UsuarioController {
    private final UsuarioService usuarios;

    public UsuarioController(UsuarioService usuarios) {
        this.usuarios = usuarios;
    }

    public record Clave(String clave) {
    }

    @GetMapping
    public List<Map<String, Object>> listar() {
        return usuarios.listar();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, UUID> crear(@RequestBody UsuarioService.Datos datos) {
        return Map.of("id", usuarios.crear(datos));
    }

    @PutMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void editar(@PathVariable UUID id, @RequestBody UsuarioService.Datos datos) {
        usuarios.editar(id, datos);
    }

    @PostMapping("/{id}/clave")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void clave(@PathVariable UUID id, @RequestBody Clave body) {
        usuarios.restablecerClave(id, body.clave());
    }

    public record Permisos(java.util.List<String> permisos) {
    }

    @PutMapping("/{id}/permisos")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void permisos(@PathVariable UUID id, @RequestBody Permisos body) {
        usuarios.permisosExtra(id, body.permisos());
    }

}
