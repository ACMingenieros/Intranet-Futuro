package pe.academiafuturo.siga.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "credencial_qr")
public class CredencialQr {
    @Id private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "estudiante_id", nullable = false) private Estudiante estudiante;
    @Column(name = "token_hash", nullable = false, unique = true, length = 64) private String tokenHash;
    @Column(name = "emitida_en", nullable = false) private Instant emitidaEn;
    @Column(name = "revocada_en") private Instant revocadaEn;

    protected CredencialQr() {}
    public CredencialQr(Estudiante estudiante, String tokenHash) {
        id = UUID.randomUUID(); this.estudiante = estudiante; this.tokenHash = tokenHash; emitidaEn = Instant.now();
    }
    public UUID getId() { return id; }
    public Estudiante getEstudiante() { return estudiante; }
    public Instant getRevocadaEn() { return revocadaEn; }
    public void revocar() { revocadaEn = Instant.now(); }
}
