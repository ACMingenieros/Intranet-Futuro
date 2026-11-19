package pe.academiafuturo.siga.service;

import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import pe.academiafuturo.siga.entity.Sede;
import pe.academiafuturo.siga.repository.SedeRepository;

@Service
public class SedeService {
    private final SedeRepository sedes;

    public SedeService(SedeRepository sedes) { this.sedes = sedes; }

    @Transactional(readOnly = true)
    public List<Sede> listar() { return sedes.findAll(); }

    @Transactional
    public Sede crear(String codigo, String nombre) {
        String normalized = codigo.trim().toUpperCase();
        if (sedes.existsByCodigoIgnoreCase(normalized)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "La sede ya existe");
        }
        return sedes.save(new Sede(normalized, nombre.trim()));
    }
}