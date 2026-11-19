package pe.academiafuturo.siga.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import pe.academiafuturo.siga.dto.*;
import pe.academiafuturo.siga.entity.*;
import pe.academiafuturo.siga.repository.*;

@Service
public class AsistenciaService {
    private final ClaseRepository clases;
    private final ClaseMatriculaRepository padrones;
    private final AsistenciaRepository asistencias;
    private final GrupoRepository grupos;
    private final MatriculaRepository matriculas;
    private final EstudianteRepository estudiantes;
    private final CredencialQrRepository credenciales;
    private final UsuarioRepository users;
    private final UsuarioSedeRepository asignaciones;
    private final SecureRandom random = new SecureRandom();

    public AsistenciaService(ClaseRepository clases, ClaseMatriculaRepository padrones,
                             AsistenciaRepository asistencias, GrupoRepository grupos,
                             MatriculaRepository matriculas, EstudianteRepository estudiantes,
                             CredencialQrRepository credenciales, UsuarioRepository users,
                             UsuarioSedeRepository asignaciones) {
        this.clases = clases; this.padrones = padrones; this.asistencias = asistencias;
        this.grupos = grupos; this.matriculas = matriculas; this.estudiantes = estudiantes;
        this.credenciales = credenciales; this.users = users; this.asignaciones = asignaciones;
    }

    @Transactional
    public ClaseResponse crearClase(CrearClaseRequest request, UUID actorId) {
        Grupo grupo = grupos.findById(request.grupoId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Grupo inexistente"));
        operador(actorId, grupo.getSede().getId());
        String metodo = request.metodo().trim().toUpperCase();
        if (!metodo.equals("QR") && !metodo.equals("LISTA")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Metodo debe ser QR o LISTA");
        }
        if (!request.fin().isAfter(request.inicio())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Fin debe ser posterior a inicio");
        }
        Clase clase = clases.save(new Clase(grupo, request.inicio(), request.fin(), request.toleranciaMinutos(), metodo));
        List<Matricula> roster = matriculas.findByGrupoIdAndEstado(grupo.getId(), "ACTIVA");
        padrones.saveAll(roster.stream().map(m -> new ClaseMatricula(clase, m)).toList());
        return ClaseResponse.from(clase);
    }

    @Transactional(readOnly = true)
    public List<ClaseResponse> listarClases(UUID actorId) {
        Usuario actor = users.findById(actorId).filter(Usuario::isActivo)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
        if ("ADMIN".equals(actor.getRol())) {
            return clases.findAll().stream().map(ClaseResponse::from).toList();
        }
        if (!"DOCENTE".equals(actor.getRol()) && !"OPERADOR".equals(actor.getRol())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        List<UUID> sedeIds = asignaciones.findSedeIdsVigentes(actorId);
        return sedeIds.isEmpty() ? List.of() : clases.findByGrupoSedeIdInOrderByInicioDesc(sedeIds)
                .stream().map(ClaseResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public List<ListaItemResponse> lista(UUID claseId, UUID actorId) {
        Clase clase = clases.findById(claseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Clase inexistente"));
        operador(actorId, clase.getGrupo().getSede().getId());
        Map<UUID, String> estados = new HashMap<>();
        for (Asistencia asistencia : asistencias.findByClaseId(claseId)) {
            estados.put(asistencia.getMatricula().getId(), asistencia.getEstado());
        }
        return padrones.findByClaseId(claseId).stream().map(item -> {
            Matricula m = item.getMatricula();
            Persona p = m.getEstudiante().getPersona();
            return new ListaItemResponse(m.getId(), m.getEstudiante().getId(), p.getNombres(), p.getApellidos(),
                    estados.getOrDefault(m.getId(), "PENDIENTE"));
        }).toList();
    }

    @Transactional
    public List<AsistenciaResponse> cerrarLista(UUID claseId, Set<UUID> faltas, UUID actorId) {
        Clase clase = clasePendiente(claseId, "LISTA", actorId);
        if (Instant.now().isBefore(clase.getInicio())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "La clase aun no inicia");
        }
        List<Matricula> roster = padrones.findByClaseId(claseId).stream().map(ClaseMatricula::getMatricula).toList();
        Set<UUID> ids = new HashSet<>();
        roster.forEach(m -> ids.add(m.getId()));
        if (!ids.containsAll(faltas)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La lista incluye matriculas ajenas a la clase");
        }
        Usuario actor = users.getReferenceById(actorId);
        List<Asistencia> rows = roster.stream().map(m -> new Asistencia(clase, m,
                faltas.contains(m.getId()) ? "FALTA" : "PRESENTE", actor)).toList();
        asistencias.saveAll(rows);
        clase.cerrar(actor);
        return rows.stream().map(AsistenciaResponse::from).toList();
    }

    @Transactional
    public CredencialQrResponse emitirCredencial(UUID estudianteId, UUID actorId) {
        users.findById(actorId).filter(u -> u.isActivo() && "ADMIN".equals(u.getRol()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
        Estudiante estudiante = estudiantes.findById(estudianteId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Estudiante inexistente"));
        credenciales.findByEstudianteIdAndRevocadaEnIsNull(estudianteId).ifPresent(CredencialQr::revocar);
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        // Flush the revocation before the partial unique index sees the replacement.
        credenciales.flush();
        CredencialQr credential = credenciales.save(new CredencialQr(estudiante, hash(token)));
        return new CredencialQrResponse(credential.getId(), estudianteId, token);
    }

    @Transactional
    public AsistenciaResponse escanear(UUID claseId, String token, UUID actorId) {
        Clase clase = clasePendiente(claseId, "QR", actorId);
        Instant now = Instant.now();
        if (now.isBefore(clase.getInicio()) || now.isAfter(clase.getFin())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Fuera de la ventana de asistencia");
        }
        CredencialQr credential = credenciales.findByTokenHashAndRevocadaEnIsNull(hash(token))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Credencial invalida"));
        Matricula matricula = matriculas.findByEstudianteIdAndGrupoIdAndEstado(
                credential.getEstudiante().getId(), clase.getGrupo().getId(), "ACTIVA")
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Estudiante sin matricula activa en el grupo"));
        if (!padrones.existsByClaseIdAndMatriculaId(claseId, matricula.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Estudiante fuera del padron de la clase");
        }
        if (asistencias.existsByClaseIdAndMatriculaId(claseId, matricula.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Asistencia ya registrada");
        }
        String estado = now.isAfter(clase.getInicio().plusSeconds(60L * clase.getToleranciaMinutos()))
                ? "TARDE" : "PRESENTE";
        return AsistenciaResponse.from(asistencias.save(new Asistencia(clase, matricula, estado,
                users.getReferenceById(actorId))));
    }

    @Transactional
    public List<AsistenciaResponse> cerrarQr(UUID claseId, UUID actorId) {
        Clase clase = clasePendiente(claseId, "QR", actorId);
        if (Instant.now().isBefore(clase.getFin())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "La ventana de asistencia aun no termina");
        }
        Set<UUID> registrados = new HashSet<>();
        asistencias.findByClaseId(claseId).forEach(a -> registrados.add(a.getMatricula().getId()));
        Usuario actor = users.getReferenceById(actorId);
        List<Asistencia> faltas = padrones.findByClaseId(claseId).stream()
                .map(ClaseMatricula::getMatricula)
                .filter(m -> !registrados.contains(m.getId()))
                .map(m -> new Asistencia(clase, m, "FALTA", actor)).toList();
        asistencias.saveAll(faltas);
        clase.cerrar(actor);
        return asistencias.findByClaseId(claseId).stream().map(AsistenciaResponse::from).toList();
    }

    private Clase clasePendiente(UUID claseId, String metodo, UUID actorId) {
        Clase clase = clases.findByIdForUpdate(claseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Clase inexistente"));
        operador(actorId, clase.getGrupo().getSede().getId());
        if (!"PENDIENTE".equals(clase.getEstado()) || !metodo.equals(clase.getMetodo())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Clase cerrada o metodo incompatible");
        }
        return clase;
    }

    private void operador(UUID actorId, UUID sedeId) {
        Usuario actor = users.findById(actorId).filter(Usuario::isActivo)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
        if ("ADMIN".equals(actor.getRol())) return;
        if (!("DOCENTE".equals(actor.getRol()) || "OPERADOR".equals(actor.getRol()))
                || !asignaciones.existsByUsuarioIdAndSedeIdAndRevocadoEnIsNull(actorId, sedeId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
    }

    private String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.US_ASCII)));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
