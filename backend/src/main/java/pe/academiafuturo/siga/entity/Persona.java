package pe.academiafuturo.siga.entity;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "persona")
public class Persona {
    @Id private UUID id;
    @Column(nullable = false, unique = true, length = 20) private String dni;
    @Column(nullable = false, length = 120) private String nombres;
    @Column(nullable = false, length = 120) private String apellidos;

    protected Persona() {}
    public Persona(String dni, String nombres, String apellidos) {
        this.id = UUID.randomUUID();
        this.dni = dni;
        this.nombres = nombres;
        this.apellidos = apellidos;
    }
    public UUID getId() { return id; }
    public String getDni() { return dni; }
    public String getNombres() { return nombres; }
    public String getApellidos() { return apellidos; }
}
