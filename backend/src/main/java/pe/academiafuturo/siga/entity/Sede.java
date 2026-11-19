package pe.academiafuturo.siga.entity;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "sede")
public class Sede {
    @Id
    private UUID id;
    @Column(nullable = false, unique = true, length = 20)
    private String codigo;
    @Column(nullable = false, length = 120)
    private String nombre;
    @Column(nullable = false)
    private boolean activo;

    protected Sede() {}

    public Sede(String codigo, String nombre) {
        this.id = UUID.randomUUID();
        this.codigo = codigo;
        this.nombre = nombre;
        this.activo = true;
    }

    public UUID getId() { return id; }
    public String getCodigo() { return codigo; }
    public String getNombre() { return nombre; }
    public boolean isActivo() { return activo; }
}