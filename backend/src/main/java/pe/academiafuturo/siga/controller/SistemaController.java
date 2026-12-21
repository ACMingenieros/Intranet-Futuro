package pe.academiafuturo.siga.controller;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import pe.academiafuturo.siga.common.Excel;
import pe.academiafuturo.siga.service.DemoService;
import pe.academiafuturo.siga.service.ExportacionService;
import pe.academiafuturo.siga.service.ImportacionAlumnoService;
import pe.academiafuturo.siga.service.SistemaService;

/** Inicio, bitácora, importación, exportación, ajustes y datos de ejemplo. */
@RestController
@RequestMapping("/api")
public class SistemaController {
    private final SistemaService sistema;
    private final ExportacionService exportacion;
    private final ImportacionAlumnoService importacion;
    private final DemoService demo;

    public SistemaController(SistemaService sistema, ExportacionService exportacion, ImportacionAlumnoService importacion,
                             DemoService demo) {
        this.sistema = sistema;
        this.exportacion = exportacion;
        this.importacion = importacion;
        this.demo = demo;
    }

    public record Tabla(List<List<String>> filas, boolean confirmar) {
    }

    public record Nombre(String nombre) {
    }

    /** Cualquier cuenta del personal, salvo con el panel abierto; cada dato depende de sus permisos. */
    @GetMapping("/inicio")
    @PreAuthorize("!hasAnyAuthority('PANEL_ACTIVO', 'PANEL_BLOQUEADO')")
    public Map<String, Object> inicio() {
        return sistema.inicio();
    }

    @GetMapping("/bitacora")
    @PreAuthorize("hasAuthority('BITACORA')")
    public Map<String, Object> bitacora(@RequestParam(required = false) LocalDate desde,
                                        @RequestParam(required = false) LocalDate hasta,
                                        @RequestParam(required = false) String usuario,
                                        @RequestParam(required = false) String accion,
                                        @RequestParam(required = false) String entidad,
                                        @RequestParam(required = false) String texto,
                                        @RequestParam(defaultValue = "0") int pagina) {
        return sistema.bitacora(desde, hasta, usuario, accion, entidad, texto, pagina);
    }

    /** Convierte un XLSX o CSV en filas para revisarlas antes de importar. */
    @PostMapping(value = "/importar/leer", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyAuthority('ALUMNOS_GESTIONAR', 'MATADERO_RESPUESTAS', 'MATADERO_GESTIONAR', 'APODERADOS')")
    public Map<String, Object> leer(@RequestParam("archivo") MultipartFile archivo) throws IOException {
        return Map.of("filas", Excel.leer(archivo.getBytes()));
    }

    @GetMapping("/importar/alumnos/plantilla")
    @PreAuthorize("hasAuthority('ALUMNOS_GESTIONAR')")
    public ResponseEntity<byte[]> plantilla() {
        return Descargas.xlsx("plantilla-alumnos.xlsx", importacion.plantilla());
    }

    @PostMapping("/importar/alumnos")
    @PreAuthorize("hasAuthority('ALUMNOS_GESTIONAR')")
    public Map<String, Object> importar(@RequestBody Tabla body) {
        return importacion.procesar(body.filas(), body.confirmar());
    }

    /** El permiso depende del módulo; lo valida el servicio. */
    @GetMapping("/exportar/{modulo}")
    public ResponseEntity<byte[]> exportar(@PathVariable String modulo,
                                           @RequestParam(required = false) LocalDate desde,
                                           @RequestParam(required = false) LocalDate hasta,
                                           @RequestParam(required = false) UUID aulaId) {
        var file = exportacion.exportar(modulo, desde, hasta, aulaId);
        return Descargas.xlsx(file.nombre(), file.contenido());
    }

    @PutMapping("/ajustes")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('AJUSTES')")
    public void ajustes(@RequestBody Nombre body) {
        sistema.guardarNombre(body.nombre());
    }

    @GetMapping("/demo")
    @PreAuthorize("hasAuthority('AJUSTES')")
    public Map<String, Object> demo() {
        return demo.estado();
    }

    @PostMapping("/demo")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('AJUSTES')")
    public void cargarDemo() {
        demo.cargar();
    }

    @DeleteMapping("/demo")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('AJUSTES')")
    public void quitarDemo() {
        demo.quitar();
    }
}
