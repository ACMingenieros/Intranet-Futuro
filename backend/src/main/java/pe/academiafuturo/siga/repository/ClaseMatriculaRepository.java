package pe.academiafuturo.siga.repository;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import pe.academiafuturo.siga.entity.ClaseMatricula;

public interface ClaseMatriculaRepository extends JpaRepository<ClaseMatricula, UUID> {
    List<ClaseMatricula> findByClaseId(UUID claseId);
    boolean existsByClaseIdAndMatriculaId(UUID claseId, UUID matriculaId);
}
