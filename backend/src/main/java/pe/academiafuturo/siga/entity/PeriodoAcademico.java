package pe.academiafuturo.siga.entity;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "periodo_academico")
public class PeriodoAcademico {
    @Id private UUID id;
    @Column(nullable = false, unique = true, length = 30) private String codigo;
    @Column(nullable = false, length = 120) private String nombre;
    protected PeriodoAcademico() {}
    public PeriodoAcademico(String codigo, String nombre) {
        this.id = UUID.randomUUID(); this.codigo = codigo; this.nombre = nombre;
    }
    public UUID getId() { return id; }
    public String getCodigo() { return codigo; }
    public String getNombre() { return nombre; }
}
