package pe.academiafuturo.siga.repository;

import java.util.List;
import java.util.UUID;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import pe.academiafuturo.siga.entity.EstudianteApoderado;

public interface EstudianteApoderadoRepository extends JpaRepository<EstudianteApoderado, UUID> {
    boolean existsByEstudianteIdAndApoderadoId(UUID estudianteId, UUID apoderadoId);
    Optional<EstudianteApoderado> findByEstudianteIdAndApoderadoId(UUID estudianteId, UUID apoderadoId);
    List<EstudianteApoderado> findByApoderadoPersonaIdAndActivoTrue(UUID personaId);
}
