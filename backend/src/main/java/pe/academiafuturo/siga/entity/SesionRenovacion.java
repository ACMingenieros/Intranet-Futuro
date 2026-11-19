package pe.academiafuturo.siga.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "sesion_renovacion")
public class SesionRenovacion {
    @Id
    private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario;
    @Column(name = "token_hash", nullable = false, unique = true, length = 64)
    private String tokenHash;
    @Column(name = "vence_en", nullable = false)
    private Instant venceEn;
    @Column(name = "revocado_en")
    private Instant revocadoEn;

    protected SesionRenovacion() {}

    public SesionRenovacion(Usuario usuario, String tokenHash, Instant venceEn) {
        this.id = UUID.randomUUID();
        this.usuario = usuario;
        this.tokenHash = tokenHash;
        this.venceEn = venceEn;
    }

    public Usuario getUsuario() { return usuario; }
    public boolean vigente(Instant now) {
        return revocadoEn == null && venceEn.isAfter(now) && usuario.isActivo();
    }
    public void revocar(Instant now) { revocadoEn = now; }
}
