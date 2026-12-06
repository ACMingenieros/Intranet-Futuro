package pe.academiafuturo.siga.service;

import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.academiafuturo.siga.common.ApiException;
import pe.academiafuturo.siga.common.Auditoria;
import pe.academiafuturo.siga.common.Db;

/** Condiciones académicas (CPU, Pre, Colegiales, ...). Renombrar una condición actualiza a sus alumnos. */
@Service
public class CondicionService {
    private final Db db;
    private final Auditoria bitacora;

    public CondicionService(Db db, Auditoria bitacora) {
        this.db = db;
        this.bitacora = bitacora;
    }

    public List<String> listar() {
        return db.list("SELECT nombre FROM condicion ORDER BY nombre").stream()
                .map(r -> (String) r.get("nombre")).toList();
    }

    @Transactional
    public void crear(String nombre) {
        String limpio = limpio(nombre);
        if (db.count("SELECT count(*) FROM condicion WHERE lower(nombre) = lower(:n)", Db.p("n", limpio)) > 0)
            throw ApiException.conflict("Esa condición ya existe");
        db.run("INSERT INTO condicion (nombre) VALUES (:n)", Db.p("n", limpio));
        bitacora.registrar("CREAR", "condicion", null, "Creó la condición " + limpio);
    }

    @Transactional
    public void renombrar(String actual, String nuevo) {
        String limpio = limpio(nuevo);
        db.require("SELECT nombre FROM condicion WHERE nombre = :n", Db.p("n", actual), "La condición no existe");
        if (db.count("SELECT count(*) FROM condicion WHERE lower(nombre) = lower(:n) AND nombre <> :a",
                Db.p("n", limpio, "a", actual)) > 0)
            throw ApiException.conflict("Ya existe otra condición con ese nombre");
        db.run("UPDATE condicion SET nombre = :nuevo WHERE nombre = :actual", Db.p("nuevo", limpio, "actual", actual));
        bitacora.registrar("EDITAR", "condicion", null, "Renombró la condición " + actual + " a " + limpio);
    }

    @Transactional
    public void eliminar(String nombre) {
        if (db.count("SELECT count(*) FROM alumno WHERE condicion = :n", Db.p("n", nombre)) > 0)
            throw ApiException.conflict("Hay alumnos con esa condición: no se puede eliminar");
        db.run("DELETE FROM condicion WHERE nombre = :n", Db.p("n", nombre));
        bitacora.registrar("ELIMINAR", "condicion", null, "Eliminó la condición " + nombre);
    }

    private static String limpio(String nombre) {
        String t = nombre == null ? "" : nombre.trim().replaceAll("\\s+", " ");
        if (t.isEmpty() || t.length() > 40) throw ApiException.bad("La condición debe tener de 1 a 40 caracteres");
        return t;
    }
}
