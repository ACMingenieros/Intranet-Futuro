package pe.academiafuturo.siga.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "usuario_sede")
public class UsuarioSede {
    @Id
    private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sede_id", nullable = false)
    private Sede sede;
    @Column(name = "asignado_en", nullable = false)
    private Instant asignadoEn;
    @Column(name = "revocado_en")
    private Instant revocadoEn;

    protected UsuarioSede() {}

    public UsuarioSede(Usuario usuario, Sede sede) {
        this.id = UUID.randomUUID();
        this.usuario = usuario;
        this.sede = sede;
        this.asignadoEn = Instant.now();
    }

    public UUID getId() { return id; }
    public Usuario getUsuario() { return usuario; }
    public Sede getSede() { return sede; }
    public Instant getAsignadoEn() { return asignadoEn; }
    public Instant getRevocadoEn() { return revocadoEn; }
    public void revocar() { this.revocadoEn = Instant.now(); }
}
