package pe.academiafuturo.siga.repository;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import pe.academiafuturo.siga.entity.PeriodoAcademico;

public interface PeriodoAcademicoRepository extends JpaRepository<PeriodoAcademico, UUID> {
    boolean existsByCodigoIgnoreCase(String codigo);
}
