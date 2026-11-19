package pe.academiafuturo.siga.service;

import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import pe.academiafuturo.siga.dto.CrearGrupoRequest;
import pe.academiafuturo.siga.entity.Grupo;
import pe.academiafuturo.siga.entity.Matricula;
import pe.academiafuturo.siga.repository.*;

@Service
public class GrupoService {
    private final GrupoRepository grupos;
    private final MatriculaRepository matriculas;
    private final SedeRepository sedes;
    private final PeriodoAcademicoRepository periodos;
    private final CicloRepository ciclos;
    private final UsuarioRepository users;

    public GrupoService(GrupoRepository grupos, MatriculaRepository matriculas, SedeRepository sedes,
                        PeriodoAcademicoRepository periodos, CicloRepository ciclos, UsuarioRepository users) {
        this.grupos = grupos; this.matriculas = matriculas; this.sedes = sedes;
        this.periodos = periodos; this.ciclos = ciclos; this.users = users;
    }

    @Transactional
    public Grupo crear(CrearGrupoRequest request, UUID actorId) {
        exigirAdmin(actorId);
        var sede = sedes.findById(request.sedeId()).filter(s -> s.isActivo())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Sede inexistente"));
        var periodo = periodos.findById(request.periodoId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Periodo inexistente"));
        var ciclo = ciclos.findById(request.cicloId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Ciclo inexistente"));
        String codigo = request.codigo().trim().toUpperCase();
        if (grupos.existsBySedeIdAndPeriodoIdAndCicloIdAndCodigoIgnoreCase(
                sede.getId(), periodo.getId(), ciclo.getId(), codigo)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Grupo duplicado");
        }
        return grupos.save(new Grupo(sede, periodo, ciclo, codigo, request.nombre().trim()));
    }

    @Transactional
    public Matricula asignar(UUID matriculaId, UUID grupoId, UUID actorId) {
        exigirAdmin(actorId);
        Matricula matricula = matriculas.findById(matriculaId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Matricula inexistente"));
        Grupo grupo = grupos.findById(grupoId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Grupo inexistente"));
        if (!"ACTIVA".equals(matricula.getEstado()) || matricula.getGrupo() != null
                || !matricula.getSede().getId().equals(grupo.getSede().getId())
                || !matricula.getPeriodo().getId().equals(grupo.getPeriodo().getId())
                || !matricula.getCiclo().getId().equals(grupo.getCiclo().getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Grupo incompatible o matricula ya asignada");
        }
        matricula.asignarGrupo(grupo);
        return matricula;
    }

    private void exigirAdmin(UUID actorId) {
        users.findById(actorId).filter(u -> u.isActivo() && "ADMIN".equals(u.getRol()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
    }
}
