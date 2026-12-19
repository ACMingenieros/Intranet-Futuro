package pe.academiafuturo.siga.service;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.academiafuturo.siga.common.*;
import pe.academiafuturo.siga.security.Actual;
import pe.academiafuturo.siga.security.UsuarioActual;

@Service
public class AulaService {
    private final Db db;
    private final Auditoria bitacora;

    public AulaService(Db db, Auditoria bitacora) {
        this.db = db;
        this.bitacora = bitacora;
    }

    public record Aula(String nombre, UUID cicloId, LocalTime horaEntrada, Integer toleranciaMin, Boolean activa) {
    }

    public record Ciclo(String nombre, LocalDate inicio, LocalDate fin, Boolean activo) {
    }

    public List<Map<String, Object>> aulas() {
        UsuarioActual user = Actual.usuario();
        return db.list("""
                SELECT a.id, a.nombre, a.ciclo_id AS "cicloId", c.nombre AS ciclo, a.hora_entrada AS "horaEntrada",
                       a.tolerancia_min AS "toleranciaMin", a.activa,
                       (SELECT count(*) FROM alumno s WHERE s.aula_id = a.id AND s.estado = 'ACTIVA') AS alumnos
                  FROM aula a LEFT JOIN ciclo_academico c ON c.id = a.ciclo_id
                 WHERE (:todas OR a.id IN (:aulas))
                 ORDER BY a.activa DESC, a.nombre
                """, Db.p("todas", user.todasLasAulas(), "aulas", Db.ids(user.aulas())));
    }

    @Transactional
    public UUID guardarAula(UUID id, Aula d) {
        String nombre = texto(d.nombre(), 80, "Escribe el nombre del aula");
        if (d.horaEntrada() == null) throw ApiException.bad("Indica la hora de entrada del aula");
        int tolerancia = d.toleranciaMin() == null ? 10 : d.toleranciaMin();
        if (tolerancia < 0 || tolerancia > 180) throw ApiException.bad("La tolerancia va de 0 a 180 minutos");
        if (d.cicloId() != null)
            db.require("SELECT id FROM ciclo_academico WHERE id = :id", Db.p("id", d.cicloId()), "Ciclo no encontrado");
        if (db.count("SELECT count(*) FROM aula WHERE lower(nombre) = lower(:n) AND id IS DISTINCT FROM CAST(:id AS uuid)",
                Db.p("n", nombre, "id", id == null ? null : id.toString())) > 0)
            throw ApiException.conflict("Ya existe un aula con ese nombre");
        var params = Db.p("nombre", nombre, "ciclo", d.cicloId(), "hora", d.horaEntrada(), "tol", tolerancia,
                "activa", d.activa() == null || d.activa());
        if (id == null) {
            id = UUID.randomUUID();
            params.put("id", id);
            db.run("""
                    INSERT INTO aula (id, nombre, ciclo_id, hora_entrada, tolerancia_min, activa)
                    VALUES (:id, :nombre, :ciclo, :hora, :tol, :activa)
                    """, params);
            bitacora.registrar("CREAR", "aula", id, "Creó el aula " + nombre, null, foto("aula", id));
        } else {
            Map<String, Object> before = foto("aula", id);
            params.put("id", id);
            db.run("""
                    UPDATE aula SET nombre = :nombre, ciclo_id = :ciclo, hora_entrada = :hora,
                           tolerancia_min = :tol, activa = :activa WHERE id = :id
                    """, params);
            bitacora.registrar("EDITAR", "aula", id, "Editó el aula " + nombre, before, foto("aula", id));
        }
        return id;
    }

    @Transactional
    public void eliminarAula(UUID id) {
        Map<String, Object> before = foto("aula", id);
        var p = Db.p("id", id);
        if (db.count("""
                SELECT (SELECT count(*) FROM alumno WHERE aula_id = :id) + (SELECT count(*) FROM alumno_aula WHERE aula_id = :id)
                     + (SELECT count(*) FROM marca WHERE aula_id = :id) + (SELECT count(*) FROM matadero_aula WHERE aula_id = :id)
                """, p) > 0)
            throw ApiException.conflict("El aula tiene alumnos, asistencias o mataderos. Desactívala en lugar de eliminarla.");
        db.run("DELETE FROM calendario_clase WHERE aula_id = :id", p);
        db.run("DELETE FROM calendario_sin_clase WHERE aula_id = :id", p);
        db.run("DELETE FROM aula WHERE id = :id", p);
        bitacora.registrar("ELIMINAR", "aula", id, "Eliminó el aula " + before.get("nombre"), before, null);
    }

    public List<Map<String, Object>> ciclos() {
        return db.list("""
                SELECT id, nombre, inicio, fin, activo,
                       (SELECT count(*) FROM aula a WHERE a.ciclo_id = c.id) AS aulas
                  FROM ciclo_academico c ORDER BY activo DESC, inicio DESC
                """);
    }

    @Transactional
    public UUID guardarCiclo(UUID id, Ciclo d) {
        String nombre = texto(d.nombre(), 80, "Escribe el nombre del ciclo");
        if (d.inicio() == null || d.fin() == null) throw ApiException.bad("Indica las fechas de inicio y fin");
        if (d.fin().isBefore(d.inicio())) throw ApiException.bad("La fecha de fin es anterior a la de inicio");
        if (db.count("SELECT count(*) FROM ciclo_academico WHERE lower(nombre) = lower(:n) AND id IS DISTINCT FROM CAST(:id AS uuid)",
                Db.p("n", nombre, "id", id == null ? null : id.toString())) > 0)
            throw ApiException.conflict("Ya existe un ciclo con ese nombre");
        var params = Db.p("nombre", nombre, "inicio", d.inicio(), "fin", d.fin(), "activo", d.activo() == null || d.activo());
        if (id == null) {
            id = UUID.randomUUID();
            params.put("id", id);
            db.run("INSERT INTO ciclo_academico (id, nombre, inicio, fin, activo) VALUES (:id, :nombre, :inicio, :fin, :activo)", params);
            bitacora.registrar("CREAR", "ciclo", id, "Creó el ciclo " + nombre, null, foto("ciclo_academico", id));
        } else {
            Map<String, Object> before = foto("ciclo_academico", id);
            params.put("id", id);
            db.run("UPDATE ciclo_academico SET nombre = :nombre, inicio = :inicio, fin = :fin, activo = :activo WHERE id = :id", params);
            bitacora.registrar("EDITAR", "ciclo", id, "Editó el ciclo " + nombre, before, foto("ciclo_academico", id));
        }
        return id;
    }

    @Transactional
    public void eliminarCiclo(UUID id) {
        Map<String, Object> before = foto("ciclo_academico", id);
        if (db.count("SELECT count(*) FROM aula WHERE ciclo_id = :id", Db.p("id", id)) > 0)
            throw ApiException.conflict("Hay aulas en este ciclo. Cámbialas de ciclo o desactiva el ciclo.");
        db.run("DELETE FROM ciclo_academico WHERE id = :id", Db.p("id", id));
        bitacora.registrar("ELIMINAR", "ciclo", id, "Eliminó el ciclo " + before.get("nombre"), before, null);
    }

    private Map<String, Object> foto(String table, UUID id) {
        // table solo recibe nombres fijos escritos en esta clase
        return db.require("SELECT * FROM " + table + " WHERE id = :id", Db.p("id", id), "Registro no encontrado");
    }

    static String texto(String value, int max, String missing) {
        String text = Texto.limpio(value);
        if (text == null) throw ApiException.bad(missing);
        if (text.length() > max) throw ApiException.bad("El texto supera los " + max + " caracteres: " + text.substring(0, 20) + "…");
        return text;
    }
}
