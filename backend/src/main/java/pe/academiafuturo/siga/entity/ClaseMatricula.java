package pe.academiafuturo.siga.entity;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "clase_matricula")
public class ClaseMatricula {
    @Id private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "clase_id", nullable = false) private Clase clase;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "matricula_id", nullable = false) private Matricula matricula;
    protected ClaseMatricula() {}
    public ClaseMatricula(Clase clase, Matricula matricula) {
        id = UUID.randomUUID(); this.clase = clase; this.matricula = matricula;
    }
    public Matricula getMatricula() { return matricula; }
}
