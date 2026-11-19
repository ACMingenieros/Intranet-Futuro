package pe.academiafuturo.siga.repository;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import pe.academiafuturo.siga.entity.Asistencia;

public interface AsistenciaRepository extends JpaRepository<Asistencia, UUID> {
    boolean existsByClaseIdAndMatriculaId(UUID claseId, UUID matriculaId);
    List<Asistencia> findByClaseId(UUID claseId);
}
