package pe.academiafuturo.siga.controller;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import pe.academiafuturo.siga.dto.LoginRequest;
import pe.academiafuturo.siga.dto.TokenResponse;
import pe.academiafuturo.siga.service.AuthService;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService auth;

    public AuthController(AuthService auth) { this.auth = auth; }

    @PostMapping("/login")
    public TokenResponse login(@Valid @RequestBody LoginRequest request) {
        return new TokenResponse(auth.login(request.email(), request.password()), "Bearer", 900);
    }
}