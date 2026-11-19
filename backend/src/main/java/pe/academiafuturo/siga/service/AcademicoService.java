package pe.academiafuturo.siga.service;

import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import pe.academiafuturo.siga.dto.*;
import pe.academiafuturo.siga.entity.*;
import pe.academiafuturo.siga.repository.*;

@Service
public class AcademicoService {
    private final UsuarioRepository users;
    private final PersonaRepository personas;
    private final EstudianteRepository estudiantes;
    private final ApoderadoRepository apoderados;
    private final EstudianteApoderadoRepository familias;
    private final PeriodoAcademicoRepository periodos;
    private final CicloRepository ciclos;
    private final SedeRepository sedes;
    private final MatriculaRepository matriculas;

    public AcademicoService(UsuarioRepository users, PersonaRepository personas,
                            EstudianteRepository estudiantes, ApoderadoRepository apoderados,
                            EstudianteApoderadoRepository familias, PeriodoAcademicoRepository periodos,
                            CicloRepository ciclos, SedeRepository sedes, MatriculaRepository matriculas) {
        this.users = users;
        this.personas = personas;
        this.estudiantes = estudiantes;
        this.apoderados = apoderados;
        this.familias = familias;
        this.periodos = periodos;
        this.ciclos = ciclos;
        this.sedes = sedes;
        this.matriculas = matriculas;
    }

    @Transactional
    public PersonaResponse crearPersona(CrearPersonaRequest request, UUID actorId) {
        exigirAdmin(actorId);
        String dni = request.dni().trim();
        String tipo = request.tipo().trim().toUpperCase();
        if (!tipo.equals("ESTUDIANTE") && !tipo.equals("APODERADO")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tipo de persona no permitido");
        }
        if (personas.existsByDni(dni)) throw new ResponseStatusException(HttpStatus.CONFLICT, "DNI ya registrado");
        Persona persona = personas.save(new Persona(dni, request.nombres().trim(), request.apellidos().trim()));
        UUID perfilId = tipo.equals("ESTUDIANTE")
                ? estudiantes.save(new Estudiante(persona)).getId()
                : apoderados.save(new Apoderado(persona)).getId();
        return PersonaResponse.from(persona, tipo, perfilId);
    }

    @Transactional
    public void vincularFamilia(UUID estudianteId, UUID apoderadoId, UUID actorId) {
        exigirAdmin(actorId);
        Estudiante estudiante = estudiantes.findById(estudianteId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Estudiante inexistente"));
        Apoderado apoderado = apoderados.findById(apoderadoId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Apoderado inexistente"));
        var existente = familias.findByEstudianteIdAndApoderadoId(estudianteId, apoderadoId);
        if (existente.isPresent()) {
            if (existente.get().isActivo()) throw new ResponseStatusException(HttpStatus.CONFLICT, "Vinculo ya registrado");
            existente.get().reactivar();
            return;
        }
        familias.save(new EstudianteApoderado(estudiante, apoderado));
    }

    @Transactional
    public void revocarFamilia(UUID estudianteId, UUID apoderadoId, UUID actorId) {
        exigirAdmin(actorId);
        EstudianteApoderado vinculo = familias.findByEstudianteIdAndApoderadoId(estudianteId, apoderadoId)
                .filter(EstudianteApoderado::isActivo)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Vinculo activo inexistente"));
        vinculo.revocar();
    }

    @Transactional
    public CatalogoResponse crearPeriodo(CrearCatalogoRequest request, UUID actorId) {
        exigirAdmin(actorId);
        String codigo = request.codigo().trim().toUpperCase();
        if (periodos.existsByCodigoIgnoreCase(codigo)) throw new ResponseStatusException(HttpStatus.CONFLICT);
        PeriodoAcademico periodo = periodos.save(new PeriodoAcademico(codigo, request.nombre().trim()));
        return new CatalogoResponse(periodo.getId(), periodo.getCodigo(), periodo.getNombre());
    }

    @Transactional
    public CatalogoResponse crearCiclo(CrearCatalogoRequest request, UUID actorId) {
        exigirAdmin(actorId);
        String codigo = request.codigo().trim().toUpperCase();
        if (ciclos.existsByCodigoIgnoreCase(codigo)) throw new ResponseStatusException(HttpStatus.CONFLICT);
        Ciclo ciclo = ciclos.save(new Ciclo(codigo, request.nombre().trim()));
        return new CatalogoResponse(ciclo.getId(), ciclo.getCodigo(), ciclo.getNombre());
    }

    @Transactional
    public MatriculaResponse matricular(CrearMatriculaRequest request, UUID actorId) {
        exigirAdmin(actorId);
        Estudiante estudiante = estudiantes.findById(request.estudianteId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Estudiante inexistente"));
        PeriodoAcademico periodo = periodos.findById(request.periodoId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Periodo inexistente"));
        Ciclo ciclo = ciclos.findById(request.cicloId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Ciclo inexistente"));
        Sede sede = sedes.findById(request.sedeId())
                .filter(Sede::isActivo)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Sede activa inexistente"));
        if (matriculas.existsByEstudianteIdAndPeriodoIdAndCicloIdAndEstado(
                estudiante.getId(), periodo.getId(), ciclo.getId(), "ACTIVA")) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Matricula activa duplicada");
        }
        return MatriculaResponse.from(matriculas.save(new Matricula(estudiante, periodo, ciclo, sede)));
    }

    @Transactional(readOnly = true)
    public List<PersonaResponse> misEstudiantes(UUID usuarioId) {
        Usuario user = exigirPortalVinculado(usuarioId);
        if ("ESTUDIANTE".equals(user.getRol())) {
            Estudiante student = estudiantes.findByPersonaId(user.getPersona().getId()).orElseThrow();
            return List.of(PersonaResponse.from(student.getPersona(), "ESTUDIANTE", student.getId()));
        }
        return familias.findByApoderadoPersonaIdAndActivoTrue(user.getPersona().getId()).stream()
                .map(v -> PersonaResponse.from(v.getEstudiante().getPersona(), "ESTUDIANTE", v.getEstudiante().getId()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<MatriculaResponse> misMatriculas(UUID usuarioId) {
        return misEstudiantes(usuarioId).stream()
                .flatMap(student -> matriculas.findByEstudianteIdOrderByCreadoEnDesc(student.perfilId()).stream())
                .map(MatriculaResponse::from).toList();
    }

    private Usuario exigirPortalVinculado(UUID usuarioId) {
        return users.findById(usuarioId)
                .filter(u -> u.isActivo() && u.getPersona() != null
                        && ("ESTUDIANTE".equals(u.getRol()) || "APODERADO".equals(u.getRol())))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
    }

    private void exigirAdmin(UUID actorId) {
        users.findById(actorId)
                .filter(u -> u.isActivo() && "ADMIN".equals(u.getRol()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
    }
}
