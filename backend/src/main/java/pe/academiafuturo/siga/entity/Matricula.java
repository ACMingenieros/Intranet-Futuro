package pe.academiafuturo.siga.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "matricula")
public class Matricula {
    @Id private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "estudiante_id", nullable = false) private Estudiante estudiante;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "periodo_id", nullable = false) private PeriodoAcademico periodo;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ciclo_id", nullable = false) private Ciclo ciclo;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sede_id", nullable = false) private Sede sede;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "grupo_id") private Grupo grupo;
    @Column(nullable = false, length = 20) private String estado;
    @Column(name = "creado_en", nullable = false) private Instant creadoEn;

    protected Matricula() {}
    public Matricula(Estudiante estudiante, PeriodoAcademico periodo, Ciclo ciclo, Sede sede) {
        this.id = UUID.randomUUID();
        this.estudiante = estudiante;
        this.periodo = periodo;
        this.ciclo = ciclo;
        this.sede = sede;
        this.estado = "ACTIVA";
        this.creadoEn = Instant.now();
    }
    public UUID getId() { return id; }
    public Estudiante getEstudiante() { return estudiante; }
    public PeriodoAcademico getPeriodo() { return periodo; }
    public Ciclo getCiclo() { return ciclo; }
    public Sede getSede() { return sede; }
    public Grupo getGrupo() { return grupo; }
    public void asignarGrupo(Grupo grupo) { this.grupo = grupo; }
    public String getEstado() { return estado; }
}
