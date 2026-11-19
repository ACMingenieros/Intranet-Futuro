package pe.academiafuturo.siga.repository;

import java.util.Optional;
import java.util.UUID;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import pe.academiafuturo.siga.entity.SesionRenovacion;

public interface SesionRenovacionRepository extends JpaRepository<SesionRenovacion, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<SesionRenovacion> findByTokenHash(String tokenHash);
}