package pe.academiafuturo.siga.controller;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import pe.academiafuturo.siga.common.Excel;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import pe.academiafuturo.siga.service.MataderoService;

@RestController
@RequestMapping("/api")
@PreAuthorize("hasAuthority('MATADERO_VER')")
public class MataderoController {
    private final MataderoService mataderos;

    public MataderoController(MataderoService mataderos) {
        this.mataderos = mataderos;
    }

    public record Estado(String estado) {
    }

    public record Tabla(List<List<String>> filas) {
    }

    @GetMapping("/cursos")
    public List<Map<String, Object>> cursos() {
        return mataderos.cursos();
    }

    @PostMapping("/cursos")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('MATADERO_GESTIONAR')")
    public Map<String, UUID> crearCurso(@RequestBody MataderoService.Curso body) {
        return Map.of("id", mataderos.guardarCurso(null, body));
    }

    @PutMapping("/cursos/{id}")
    @PreAuthorize("hasAuthority('MATADERO_GESTIONAR')")
    public Map<String, UUID> editarCurso(@PathVariable UUID id, @RequestBody MataderoService.Curso body) {
        return Map.of("id", mataderos.guardarCurso(id, body));
    }

    @GetMapping("/mataderos")
    public List<Map<String, Object>> listar(@RequestParam(required = false) LocalDate desde,
                                            @RequestParam(required = false) LocalDate hasta,
                                            @RequestParam(required = false) UUID aulaId,
                                            @RequestParam(required = false) String estado) {
        return mataderos.listar(desde, hasta, aulaId, estado);
    }

    @GetMapping("/mataderos/resultados")
    public Map<String, Object> resultados(@RequestParam(required = false) LocalDate desde,
                                          @RequestParam(required = false) LocalDate hasta,
                                          @RequestParam(required = false) UUID aulaId) {
        return mataderos.resultados(desde, hasta, aulaId);
    }

    @GetMapping("/mataderos/{id}")
    public Map<String, Object> detalle(@PathVariable UUID id) {
        return mataderos.detalle(id);
    }

    @GetMapping("/mataderos/plantilla-preguntas")
    @PreAuthorize("hasAuthority('MATADERO_GESTIONAR')")
    public ResponseEntity<byte[]> plantillaPreguntas() {
        byte[] content = new Excel.Libro()
                .hoja("Preguntas", List.of("Curso", "Enunciado", "Respuesta correcta"),
                        List.of(List.of("", "", "")))
                .opciones(0, 1, 500, 2, 2, "A", "B", "C", "D", "E")
                .ancho(0, 0, 28).ancho(0, 1, 64).ancho(0, 2, 24)
                .bytes();
        return Descargas.xlsx("formato-preguntas-matadero.xlsx", content);
    }

    @PostMapping("/mataderos")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('MATADERO_GESTIONAR')")
    public Map<String, UUID> crear(@RequestBody MataderoService.Datos body) {
        return Map.of("id", mataderos.guardar(null, body));
    }

    @PutMapping("/mataderos/{id}")
    @PreAuthorize("hasAuthority('MATADERO_GESTIONAR')")
    public Map<String, UUID> editar(@PathVariable UUID id, @RequestBody MataderoService.Datos body) {
        return Map.of("id", mataderos.guardar(id, body));
    }

    @PostMapping("/mataderos/{id}/estado")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('MATADERO_GESTIONAR')")
    public void estado(@PathVariable UUID id, @RequestBody Estado body) {
        mataderos.cambiarEstado(id, body.estado());
    }

    @DeleteMapping("/mataderos/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('MATADERO_GESTIONAR')")
    public void eliminar(@PathVariable UUID id) {
        mataderos.eliminar(id);
    }

    @PutMapping("/mataderos/{id}/hojas")
    @PreAuthorize("hasAuthority('MATADERO_RESPUESTAS')")
    public List<Map<String, Object>> hojas(@PathVariable UUID id, @RequestBody MataderoService.Guardar body) {
        return mataderos.guardarHojas(id, body);
    }

    @PostMapping("/mataderos/{id}/revisar")
    @PreAuthorize("hasAuthority('MATADERO_RESPUESTAS')")
    public Map<String, Object> revisar(@PathVariable UUID id, @RequestBody Tabla body) {
        return mataderos.revisar(id, body.filas());
    }

    @GetMapping("/mataderos/{id}/plantilla")
    @PreAuthorize("hasAuthority('MATADERO_RESPUESTAS')")
    public ResponseEntity<byte[]> plantilla(@PathVariable UUID id) {
        return Descargas.xlsx("plantilla-matadero.xlsx", mataderos.plantilla(id));
    }
}
