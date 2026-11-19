package pe.academiafuturo.siga.repository;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import pe.academiafuturo.siga.entity.Matricula;

public interface MatriculaRepository extends JpaRepository<Matricula, UUID> {
    boolean existsByEstudianteIdAndPeriodoIdAndCicloIdAndEstado(UUID estudianteId, UUID periodoId, UUID cicloId, String estado);
    List<Matricula> findByEstudianteIdOrderByCreadoEnDesc(UUID estudianteId);
    List<Matricula> findByGrupoIdAndEstado(UUID grupoId, String estado);
    java.util.Optional<Matricula> findByEstudianteIdAndGrupoIdAndEstado(UUID estudianteId, UUID grupoId, String estado);
}
