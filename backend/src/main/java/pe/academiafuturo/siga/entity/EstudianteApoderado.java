package pe.academiafuturo.siga.entity;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "estudiante_apoderado")
public class EstudianteApoderado {
    @Id private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "estudiante_id", nullable = false)
    private Estudiante estudiante;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "apoderado_id", nullable = false)
    private Apoderado apoderado;
    @Column(nullable = false) private boolean activo;

    protected EstudianteApoderado() {}
    public EstudianteApoderado(Estudiante estudiante, Apoderado apoderado) {
        this.id = UUID.randomUUID();
        this.estudiante = estudiante;
        this.apoderado = apoderado;
        this.activo = true;
    }
    public Estudiante getEstudiante() { return estudiante; }
    public Apoderado getApoderado() { return apoderado; }
    public boolean isActivo() { return activo; }
    public void reactivar() { activo = true; }
    public void revocar() { activo = false; }
}
