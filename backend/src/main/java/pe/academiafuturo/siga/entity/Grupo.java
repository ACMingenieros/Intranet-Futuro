package pe.academiafuturo.siga.entity;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "grupo")
public class Grupo {
    @Id private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sede_id", nullable = false) private Sede sede;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "periodo_id", nullable = false) private PeriodoAcademico periodo;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ciclo_id", nullable = false) private Ciclo ciclo;
    @Column(nullable = false, length = 30) private String codigo;
    @Column(nullable = false, length = 120) private String nombre;

    protected Grupo() {}
    public Grupo(Sede sede, PeriodoAcademico periodo, Ciclo ciclo, String codigo, String nombre) {
        id = UUID.randomUUID(); this.sede = sede; this.periodo = periodo; this.ciclo = ciclo;
        this.codigo = codigo; this.nombre = nombre;
    }
    public UUID getId() { return id; }
    public Sede getSede() { return sede; }
    public PeriodoAcademico getPeriodo() { return periodo; }
    public Ciclo getCiclo() { return ciclo; }
    public String getCodigo() { return codigo; }
    public String getNombre() { return nombre; }
}
