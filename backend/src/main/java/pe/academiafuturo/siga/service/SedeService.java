package pe.academiafuturo.siga.service;

import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import pe.academiafuturo.siga.entity.Sede;
import pe.academiafuturo.siga.repository.SedeRepository;
import pe.academiafuturo.siga.repository.UsuarioSedeRepository;
import pe.academiafuturo.siga.repository.UsuarioRepository;

@Service
public class SedeService {
    private final SedeRepository sedes;
    private final UsuarioSedeRepository assignments;
    private final UsuarioRepository users;

    public SedeService(SedeRepository sedes, UsuarioSedeRepository assignments, UsuarioRepository users) {
        this.sedes = sedes;
        this.assignments = assignments;
        this.users = users;
    }

    @Transactional(readOnly = true)
    public List<Sede> listarAutorizadas(UUID usuarioId) {
        var user = users.findById(usuarioId)
                .filter(u -> u.isActivo())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
        if ("ADMIN".equals(user.getRol())) return sedes.findAll();
        List<UUID> ids = assignments.findSedeIdsVigentes(usuarioId);
        return ids.isEmpty() ? List.of() : sedes.findByIdInAndActivoTrue(ids);
    }

    @Transactional(readOnly = true)
    public Sede buscarAutorizada(UUID usuarioId, UUID sedeId) {
        var user = users.findById(usuarioId)
                .filter(u -> u.isActivo())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
        Sede sede = sedes.findById(sedeId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Sede inexistente"));
        if (!"ADMIN".equals(user.getRol())
                && (!sede.isActivo() || !assignments.existsByUsuarioIdAndSedeIdAndRevocadoEnIsNull(usuarioId, sedeId))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        return sede;
    }

    @Transactional
    public Sede crear(String codigo, String nombre) {
        String normalized = codigo.trim().toUpperCase();
        if (sedes.existsByCodigoIgnoreCase(normalized)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "La sede ya existe");
        }
        return sedes.save(new Sede(normalized, nombre.trim()));
    }
}
