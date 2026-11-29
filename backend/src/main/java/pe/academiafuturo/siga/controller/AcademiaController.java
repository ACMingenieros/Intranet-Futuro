package pe.academiafuturo.siga.controller;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import pe.academiafuturo.siga.service.AlumnoService;
import pe.academiafuturo.siga.service.ApoderadoService;
import pe.academiafuturo.siga.service.AulaService;

/** Aulas, ciclos, alumnos y apoderados. */
@RestController
@RequestMapping("/api")
public class AcademiaController {
    private final AulaService aulas;
    private final AlumnoService alumnos;
    private final ApoderadoService apoderados;

    public AcademiaController(AulaService aulas, AlumnoService alumnos, ApoderadoService apoderados) {
        this.aulas = aulas;
        this.alumnos = alumnos;
        this.apoderados = apoderados;
    }

    private static Map<String, UUID> id(UUID value) {
        return Map.of("id", value);
    }

    @GetMapping("/aulas")
    @PreAuthorize("hasAuthority('AULAS_VER')")
    public List<Map<String, Object>> aulas() {
        return aulas.aulas();
    }

    @PostMapping("/aulas")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('AULAS_GESTIONAR')")
    public Map<String, UUID> crearAula(@RequestBody AulaService.Aula body) {
        return id(aulas.guardarAula(null, body));
    }

    @PutMapping("/aulas/{aulaId}")
    @PreAuthorize("hasAuthority('AULAS_GESTIONAR')")
    public Map<String, UUID> editarAula(@PathVariable UUID aulaId, @RequestBody AulaService.Aula body) {
        return id(aulas.guardarAula(aulaId, body));
    }

    @DeleteMapping("/aulas/{aulaId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('AULAS_GESTIONAR')")
    public void eliminarAula(@PathVariable UUID aulaId) {
        aulas.eliminarAula(aulaId);
    }

    @GetMapping("/ciclos")
    @PreAuthorize("hasAuthority('AULAS_VER')")
    public List<Map<String, Object>> ciclos() {
        return aulas.ciclos();
    }

    @PostMapping("/ciclos")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('AULAS_GESTIONAR')")
    public Map<String, UUID> crearCiclo(@RequestBody AulaService.Ciclo body) {
        return id(aulas.guardarCiclo(null, body));
    }

    @PutMapping("/ciclos/{cicloId}")
    @PreAuthorize("hasAuthority('AULAS_GESTIONAR')")
    public Map<String, UUID> editarCiclo(@PathVariable UUID cicloId, @RequestBody AulaService.Ciclo body) {
        return id(aulas.guardarCiclo(cicloId, body));
    }

    @DeleteMapping("/ciclos/{cicloId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('AULAS_GESTIONAR')")
    public void eliminarCiclo(@PathVariable UUID cicloId) {
        aulas.eliminarCiclo(cicloId);
    }

    @GetMapping("/alumnos")
    @PreAuthorize("hasAuthority('ALUMNOS_VER')")
    public List<Map<String, Object>> alumnos() {
        return alumnos.listar();
    }

    @GetMapping("/alumnos/{alumnoId}")
    @PreAuthorize("hasAuthority('ALUMNOS_VER')")
    public Map<String, Object> ficha(@PathVariable UUID alumnoId) {
        return alumnos.ficha(alumnoId);
    }

    @PostMapping("/alumnos")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('ALUMNOS_GESTIONAR')")
    public Map<String, UUID> crearAlumno(@RequestBody AlumnoService.Datos body) {
        return id(alumnos.crear(body));
    }

    @PutMapping("/alumnos/{alumnoId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('ALUMNOS_GESTIONAR')")
    public void editarAlumno(@PathVariable UUID alumnoId, @RequestBody AlumnoService.Datos body) {
        alumnos.editar(alumnoId, body);
    }

    @DeleteMapping("/alumnos/{alumnoId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('ALUMNOS_GESTIONAR')")
    public void eliminarAlumno(@PathVariable UUID alumnoId) {
        alumnos.eliminar(alumnoId);
    }

    @GetMapping("/apoderados")
    @PreAuthorize("hasAuthority('APODERADOS')")
    public List<Map<String, Object>> apoderados() {
        return apoderados.listar();
    }

    @PostMapping("/apoderados")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('APODERADOS')")
    public Map<String, UUID> crearApoderado(@RequestBody ApoderadoService.Datos body) {
        return id(apoderados.guardar(null, body));
    }

    @PutMapping("/apoderados/{apoderadoId}")
    @PreAuthorize("hasAuthority('APODERADOS')")
    public Map<String, UUID> editarApoderado(@PathVariable UUID apoderadoId, @RequestBody ApoderadoService.Datos body) {
        return id(apoderados.guardar(apoderadoId, body));
    }

    @DeleteMapping("/apoderados/{apoderadoId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('APODERADOS')")
    public void eliminarApoderado(@PathVariable UUID apoderadoId) {
        apoderados.eliminar(apoderadoId);
    }
}
