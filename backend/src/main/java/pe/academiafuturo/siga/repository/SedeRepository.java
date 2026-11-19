package pe.academiafuturo.siga.repository;

import java.util.UUID;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import pe.academiafuturo.siga.entity.Sede;

public interface SedeRepository extends JpaRepository<Sede, UUID> {
    boolean existsByCodigoIgnoreCase(String codigo);
    List<Sede> findByIdInAndActivoTrue(List<UUID> ids);
}
