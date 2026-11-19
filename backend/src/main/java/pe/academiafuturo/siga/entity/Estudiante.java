package pe.academiafuturo.siga.entity;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "estudiante")
public class Estudiante {
    @Id private UUID id;
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "persona_id", nullable = false, unique = true)
    private Persona persona;

    protected Estudiante() {}
    public Estudiante(Persona persona) { this.id = UUID.randomUUID(); this.persona = persona; }
    public UUID getId() { return id; }
    public Persona getPersona() { return persona; }
}
