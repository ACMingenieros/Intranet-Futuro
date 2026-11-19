package pe.academiafuturo.siga.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;
import pe.academiafuturo.siga.entity.Usuario;
import pe.academiafuturo.siga.repository.UsuarioRepository;

@Configuration
public class BootstrapAdminConfig {
    @Bean
    CommandLineRunner bootstrapAdmin(
            UsuarioRepository users,
            PasswordEncoder passwords,
            @Value("${siga.bootstrap.email}") String email,
            @Value("${siga.bootstrap.password}") String password) {
        return args -> {
            String normalized = email.trim().toLowerCase();
            if (users.count() == 0) {
                users.save(new Usuario(normalized, passwords.encode(password), "ADMIN"));
            }
        };
    }
}