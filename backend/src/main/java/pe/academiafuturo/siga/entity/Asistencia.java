package pe.academiafuturo.siga.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "asistencia")
public class Asistencia {
    @Id private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "clase_id", nullable = false) private Clase clase;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "matricula_id", nullable = false) private Matricula matricula;
    @Column(nullable = false, length = 10) private String estado;
    @Column(name = "registrada_en", nullable = false) private Instant registradaEn;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "registrada_por", nullable = false) private Usuario registradaPor;

    protected Asistencia() {}
    public Asistencia(Clase clase, Matricula matricula, String estado, Usuario actor) {
        id = UUID.randomUUID(); this.clase = clase; this.matricula = matricula;
        this.estado = estado; registradaEn = Instant.now(); registradaPor = actor;
    }
    public UUID getId() { return id; }
    public Matricula getMatricula() { return matricula; }
    public String getEstado() { return estado; }
    public Instant getRegistradaEn() { return registradaEn; }
    public Usuario getRegistradaPor() { return registradaPor; }
}
