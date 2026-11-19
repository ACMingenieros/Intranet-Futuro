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

@Service
public class SedeService {
    private final SedeRepository sedes;
    private final UsuarioSedeRepository assignments;

    public SedeService(SedeRepository sedes, UsuarioSedeRepository assignments) {
        this.sedes = sedes;
        this.assignments = assignments;
    }

    @Transactional(readOnly = true)
    public List<Sede> listar() { return sedes.findAll(); }

    @Transactional(readOnly = true)
    public List<Sede> listarAutorizadas(UUID usuarioId) {
        List<UUID> ids = assignments.findSedeIdsVigentes(usuarioId);
        return ids.isEmpty() ? List.of() : sedes.findByIdInAndActivoTrue(ids);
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
