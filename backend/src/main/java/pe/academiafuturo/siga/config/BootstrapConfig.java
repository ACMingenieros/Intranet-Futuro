package pe.academiafuturo.siga.config;

import java.util.UUID;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import pe.academiafuturo.siga.common.Auditoria;
import pe.academiafuturo.siga.common.Db;
import pe.academiafuturo.siga.security.Claves;

/** Crea el primer superadministrador cuando no existe ninguno. */
@Configuration
public class BootstrapConfig {
    @Bean
    CommandLineRunner superadminInicial(Db db, Claves claves, Auditoria bitacora,
                                        @Value("${siga.bootstrap.login}") String login,
                                        @Value("${siga.bootstrap.password}") String password) {
        return args -> {
            if (db.count("SELECT count(*) FROM usuario WHERE rol = 'SUPERADMIN' AND activo", Db.p()) > 0) return;
            String normalized = login.trim().toLowerCase();
            UUID id = UUID.randomUUID();
            db.run("""
                    INSERT INTO usuario (id, login, nombre, password_hash, rol, activo, debe_cambiar_clave)
                    VALUES (:id, :login, 'Superadministrador', :hash, 'SUPERADMIN', TRUE, TRUE)
                    """, Db.p("id", id, "login", normalized, "hash", claves.cifrar(password)));
            bitacora.registrar("CREAR", "usuario", id, "Se creó el superadministrador inicial " + normalized);
            LoggerFactory.getLogger(BootstrapConfig.class).info("Superadministrador inicial creado: {}", normalized);
        };
    }
}
