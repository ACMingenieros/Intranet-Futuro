package pe.academiafuturo.siga.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "clase")
public class Clase {
    @Id private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "grupo_id", nullable = false) private Grupo grupo;
    @Column(nullable = false) private Instant inicio;
    @Column(nullable = false) private Instant fin;
    @Column(name = "tolerancia_minutos", nullable = false) private int toleranciaMinutos;
    @Column(nullable = false, length = 10) private String metodo;
    @Column(nullable = false, length = 12) private String estado;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cerrada_por") private Usuario cerradaPor;
    @Column(name = "cerrada_en") private Instant cerradaEn;

    protected Clase() {}
    public Clase(Grupo grupo, Instant inicio, Instant fin, int toleranciaMinutos, String metodo) {
        id = UUID.randomUUID(); this.grupo = grupo; this.inicio = inicio; this.fin = fin;
        this.toleranciaMinutos = toleranciaMinutos; this.metodo = metodo; estado = "PENDIENTE";
    }
    public UUID getId() { return id; }
    public Grupo getGrupo() { return grupo; }
    public Instant getInicio() { return inicio; }
    public Instant getFin() { return fin; }
    public int getToleranciaMinutos() { return toleranciaMinutos; }
    public String getMetodo() { return metodo; }
    public String getEstado() { return estado; }
    public Usuario getCerradaPor() { return cerradaPor; }
    public Instant getCerradaEn() { return cerradaEn; }
    public void cerrar(Usuario actor) { estado = "CERRADA"; cerradaPor = actor; cerradaEn = Instant.now(); }
}
