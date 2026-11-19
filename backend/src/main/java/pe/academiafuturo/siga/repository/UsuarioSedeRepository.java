package pe.academiafuturo.siga.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import pe.academiafuturo.siga.entity.UsuarioSede;

public interface UsuarioSedeRepository extends JpaRepository<UsuarioSede, UUID> {
    boolean existsByUsuarioIdAndSedeIdAndRevocadoEnIsNull(UUID usuarioId, UUID sedeId);
    Optional<UsuarioSede> findByUsuarioIdAndSedeIdAndRevocadoEnIsNull(UUID usuarioId, UUID sedeId);
    List<UsuarioSede> findByUsuarioIdOrderByAsignadoEnDesc(UUID usuarioId);

    @Query("select a.sede.id from UsuarioSede a where a.usuario.id = :usuarioId and a.revocadoEn is null")
    List<UUID> findSedeIdsVigentes(UUID usuarioId);
}
