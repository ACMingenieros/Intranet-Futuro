package pe.academiafuturo.siga.repository;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import pe.academiafuturo.siga.entity.CredencialQr;

public interface CredencialQrRepository extends JpaRepository<CredencialQr, UUID> {
    Optional<CredencialQr> findByEstudianteIdAndRevocadaEnIsNull(UUID estudianteId);
    Optional<CredencialQr> findByTokenHashAndRevocadaEnIsNull(String tokenHash);
}
