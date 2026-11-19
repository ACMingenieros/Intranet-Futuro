package pe.academiafuturo.siga.service;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import pe.academiafuturo.siga.entity.Usuario;
import pe.academiafuturo.siga.entity.UsuarioSede;
import pe.academiafuturo.siga.repository.SedeRepository;
import pe.academiafuturo.siga.repository.UsuarioRepository;
import pe.academiafuturo.siga.repository.UsuarioSedeRepository;

@Service
public class UsuarioService {
    private static final Set<String> ROLES_PERSONAL = Set.of("COORDINADOR", "SECRETARIA", "DOCENTE", "OPERADOR");
    private final UsuarioRepository users;
    private final SedeRepository sedes;
    private final UsuarioSedeRepository assignments;
    private final PasswordEncoder passwords;

    public UsuarioService(UsuarioRepository users, SedeRepository sedes,
                          UsuarioSedeRepository assignments, PasswordEncoder passwords) {
        this.users = users;
        this.sedes = sedes;
        this.assignments = assignments;
        this.passwords = passwords;
    }

    @Transactional
    public Usuario crear(String email, String password, String rol) {
        String normalizedEmail = email.trim().toLowerCase();
        String normalizedRole = rol.trim().toUpperCase();
        if (!ROLES_PERSONAL.contains(normalizedRole)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Rol de personal no permitido");
        }
        if (users.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "El usuario ya existe");
        }
        return users.save(new Usuario(normalizedEmail, passwords.encode(password), normalizedRole));
    }

    @Transactional
    public UsuarioSede asignar(UUID usuarioId, UUID sedeId, UUID actorId) {
        Usuario actor = users.findById(actorId)
                .filter(u -> u.isActivo() && "ADMIN".equals(u.getRol()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
        Usuario user = users.findById(usuarioId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario inexistente"));
        var sede = sedes.findById(sedeId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Sede inexistente"));
        if (!user.isActivo() || !sede.isActivo()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Usuario o sede inactivos");
        }
        if ("ADMIN".equals(user.getRol())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El administrador tiene alcance global");
        }
        if (assignments.existsByUsuarioIdAndSedeIdAndRevocadoEnIsNull(usuarioId, sedeId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "La asignacion ya existe");
        }
        return assignments.save(new UsuarioSede(user, sede, actor));
    }

    @Transactional
    public void revocar(UUID usuarioId, UUID sedeId, UUID actorId) {
        Usuario actor = users.findById(actorId)
                .filter(u -> u.isActivo() && "ADMIN".equals(u.getRol()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
        UsuarioSede assignment = assignments.findByUsuarioIdAndSedeIdAndRevocadoEnIsNull(usuarioId, sedeId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Asignacion inexistente"));
        assignment.revocar(actor);
    }

    @Transactional(readOnly = true)
    public List<UsuarioSede> historial(UUID usuarioId) {
        if (!users.existsById(usuarioId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario inexistente");
        }
        return assignments.findByUsuarioIdOrderByAsignadoEnDesc(usuarioId);
    }
}
