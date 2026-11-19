package pe.academiafuturo.siga.repository;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import pe.academiafuturo.siga.entity.Persona;

public interface PersonaRepository extends JpaRepository<Persona, UUID> {
    boolean existsByDni(String dni);
}
