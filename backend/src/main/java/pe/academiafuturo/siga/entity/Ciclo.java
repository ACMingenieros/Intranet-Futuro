package pe.academiafuturo.siga.entity;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "ciclo")
public class Ciclo {
    @Id private UUID id;
    @Column(nullable = false, unique = true, length = 30) private String codigo;
    @Column(nullable = false, length = 120) private String nombre;
    protected Ciclo() {}
    public Ciclo(String codigo, String nombre) {
        this.id = UUID.randomUUID(); this.codigo = codigo; this.nombre = nombre;
    }
    public UUID getId() { return id; }
    public String getCodigo() { return codigo; }
    public String getNombre() { return nombre; }
}
