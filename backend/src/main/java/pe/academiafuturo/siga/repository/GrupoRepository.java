package pe.academiafuturo.siga.repository;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import pe.academiafuturo.siga.entity.Grupo;

public interface GrupoRepository extends JpaRepository<Grupo, UUID> {
    boolean existsBySedeIdAndPeriodoIdAndCicloIdAndCodigoIgnoreCase(
            UUID sedeId, UUID periodoId, UUID cicloId, String codigo);
}
