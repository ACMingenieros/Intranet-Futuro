package pe.academiafuturo.siga.repository;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import pe.academiafuturo.siga.entity.Estudiante;

public interface EstudianteRepository extends JpaRepository<Estudiante, UUID> {
    Optional<Estudiante> findByPersonaId(UUID personaId);
    boolean existsByPersonaId(UUID personaId);
}
