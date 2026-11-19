package pe.academiafuturo.siga.controller;

import java.util.List;
import java.util.UUID;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import pe.academiafuturo.siga.dto.*;
import pe.academiafuturo.siga.service.AsistenciaService;
import pe.academiafuturo.siga.service.GrupoService;

@RestController
public class AsistenciaController {
    private final GrupoService grupos;
    private final AsistenciaService asistencia;

    public AsistenciaController(GrupoService grupos, AsistenciaService asistencia) {
        this.grupos = grupos; this.asistencia = asistencia;
    }

    @PostMapping("/api/grupos")
    @ResponseStatus(HttpStatus.CREATED)
    public GrupoResponse crearGrupo(@Valid @RequestBody CrearGrupoRequest request, @AuthenticationPrincipal Jwt jwt) {
        return GrupoResponse.from(grupos.crear(request, UUID.fromString(jwt.getSubject())));
    }

    @PutMapping("/api/matriculas/{matriculaId}/grupo/{grupoId}")
    public MatriculaResponse asignarGrupo(@PathVariable UUID matriculaId, @PathVariable UUID grupoId,
                                          @AuthenticationPrincipal Jwt jwt) {
        return MatriculaResponse.from(grupos.asignar(matriculaId, grupoId, UUID.fromString(jwt.getSubject())));
    }

    @PostMapping("/api/clases")
    @ResponseStatus(HttpStatus.CREATED)
    public ClaseResponse crearClase(@Valid @RequestBody CrearClaseRequest request, @AuthenticationPrincipal Jwt jwt) {
        return asistencia.crearClase(request, UUID.fromString(jwt.getSubject()));
    }

    @GetMapping("/api/clases")
    public List<ClaseResponse> listarClases(@AuthenticationPrincipal Jwt jwt) {
        return asistencia.listarClases(UUID.fromString(jwt.getSubject()));
    }

    @GetMapping("/api/clases/{claseId}/lista")
    public List<ListaItemResponse> lista(@PathVariable UUID claseId, @AuthenticationPrincipal Jwt jwt) {
        return asistencia.lista(claseId, UUID.fromString(jwt.getSubject()));
    }

    @PostMapping("/api/clases/{claseId}/confirmar-lista")
    public List<AsistenciaResponse> confirmarLista(@PathVariable UUID claseId,
            @Valid @RequestBody CerrarListaRequest request, @AuthenticationPrincipal Jwt jwt) {
        return asistencia.cerrarLista(claseId, request.faltas(), UUID.fromString(jwt.getSubject()));
    }

    @PostMapping("/api/estudiantes/{estudianteId}/credencial-qr")
    @ResponseStatus(HttpStatus.CREATED)
    public CredencialQrResponse emitirCredencial(@PathVariable UUID estudianteId, @AuthenticationPrincipal Jwt jwt) {
        return asistencia.emitirCredencial(estudianteId, UUID.fromString(jwt.getSubject()));
    }

    @PostMapping("/api/clases/{claseId}/escanear")
    @ResponseStatus(HttpStatus.CREATED)
    public AsistenciaResponse escanear(@PathVariable UUID claseId, @Valid @RequestBody EscanearQrRequest request,
                                       @AuthenticationPrincipal Jwt jwt) {
        return asistencia.escanear(claseId, request.token(), UUID.fromString(jwt.getSubject()));
    }

    @PostMapping("/api/clases/{claseId}/cerrar-qr")
    public List<AsistenciaResponse> cerrarQr(@PathVariable UUID claseId, @AuthenticationPrincipal Jwt jwt) {
        return asistencia.cerrarQr(claseId, UUID.fromString(jwt.getSubject()));
    }
}
