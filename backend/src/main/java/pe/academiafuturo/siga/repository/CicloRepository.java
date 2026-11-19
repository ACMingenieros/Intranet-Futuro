package pe.academiafuturo.siga.repository;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import pe.academiafuturo.siga.entity.Ciclo;

public interface CicloRepository extends JpaRepository<Ciclo, UUID> {
    boolean existsByCodigoIgnoreCase(String codigo);
}
