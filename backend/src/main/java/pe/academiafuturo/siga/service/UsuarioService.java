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
import pe.academiafuturo.siga.repository.PersonaRepository;
import pe.academiafuturo.siga.repository.EstudianteRepository;
import pe.academiafuturo.siga.repository.ApoderadoRepository;

@Service
public class UsuarioService {
    private static final Set<String> ROLES_USUARIO = Set.of(
            "ADMIN", "COORDINADOR", "SECRETARIA", "DOCENTE", "OPERADOR", "TRABAJADOR",
            "ESTUDIANTE", "APODERADO");
    private static final Set<String> ROLES_CON_SEDE = Set.of(
            "COORDINADOR", "SECRETARIA", "DOCENTE", "OPERADOR", "TRABAJADOR");
    private final UsuarioRepository users;
    private final SedeRepository sedes;
    private final UsuarioSedeRepository assignments;
    private final PasswordEncoder passwords;
    private final PersonaRepository personas;
    private final EstudianteRepository estudiantes;
    private final ApoderadoRepository apoderados;

    public UsuarioService(UsuarioRepository users, SedeRepository sedes,
                          UsuarioSedeRepository assignments, PasswordEncoder passwords,
                          PersonaRepository personas, EstudianteRepository estudiantes,
                          ApoderadoRepository apoderados) {
        this.users = users;
        this.sedes = sedes;
        this.assignments = assignments;
        this.passwords = passwords;
        this.personas = personas;
        this.estudiantes = estudiantes;
        this.apoderados = apoderados;
    }

    @Transactional
    public Usuario crear(String email, String password, String rol, UUID actorId) {
        administradorActivo(actorId);
        String normalizedEmail = email.trim().toLowerCase();
        String normalizedRole = rol.trim().toUpperCase();
        if (!ROLES_USUARIO.contains(normalizedRole)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Rol no permitido");
        }
        if (users.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "El usuario ya existe");
        }
        return users.save(new Usuario(normalizedEmail, passwords.encode(password), normalizedRole));
    }

    @Transactional
    public Usuario vincularPersona(UUID usuarioId, UUID personaId, UUID actorId) {
        administradorActivo(actorId);
        Usuario user = users.findById(usuarioId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario inexistente"));
        var persona = personas.findById(personaId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Persona inexistente"));
        if (user.getPersona() != null || users.existsByPersonaId(personaId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cuenta o persona ya vinculada");
        }
        if ("ESTUDIANTE".equals(user.getRol()) && !estudiantes.existsByPersonaId(personaId)
                || "APODERADO".equals(user.getRol()) && !apoderados.existsByPersonaId(personaId)
                || !"ESTUDIANTE".equals(user.getRol()) && !"APODERADO".equals(user.getRol())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tipo de persona incompatible con la cuenta");
        }
        user.vincularPersona(persona);
        return user;
    }

    @Transactional
    public UsuarioSede asignar(UUID usuarioId, UUID sedeId, UUID actorId) {
        Usuario actor = administradorActivo(actorId);
        Usuario user = users.findById(usuarioId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario inexistente"));
        if (!ROLES_CON_SEDE.contains(user.getRol())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Este rol no usa asignaciones directas de sede");
        }
        var sede = sedes.findById(sedeId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Sede inexistente"));
        if (!user.isActivo() || !sede.isActivo()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Usuario o sede inactivos");
        }
        if (assignments.existsByUsuarioIdAndSedeIdAndRevocadoEnIsNull(usuarioId, sedeId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "La asignacion ya existe");
        }
        return assignments.save(new UsuarioSede(user, sede, actor));
    }

    @Transactional
    public void revocar(UUID usuarioId, UUID sedeId, UUID actorId) {
        Usuario actor = administradorActivo(actorId);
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

    private Usuario administradorActivo(UUID actorId) {
        return users.findById(actorId)
                .filter(u -> u.isActivo() && "ADMIN".equals(u.getRol()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
    }
}
