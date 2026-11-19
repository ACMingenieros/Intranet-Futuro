package pe.academiafuturo.siga.repository;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import pe.academiafuturo.siga.entity.Apoderado;

public interface ApoderadoRepository extends JpaRepository<Apoderado, UUID> {
    Optional<Apoderado> findByPersonaId(UUID personaId);
    boolean existsByPersonaId(UUID personaId);
}
