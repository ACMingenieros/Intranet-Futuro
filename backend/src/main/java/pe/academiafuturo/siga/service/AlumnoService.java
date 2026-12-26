package pe.academiafuturo.siga.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.academiafuturo.siga.common.*;
import pe.academiafuturo.siga.security.Actual;
import pe.academiafuturo.siga.security.Claves;
import pe.academiafuturo.siga.security.Permiso;
import pe.academiafuturo.siga.security.UsuarioActual;

@Service
public class AlumnoService {
    private static final List<String> ESTADOS = List.of("ACTIVA", "PENDIENTE", "RETIRADA");
    private final Db db;
    private final Reloj reloj;
    private final Auditoria bitacora;
    private final CuentaAlumnoService cuentas;
    private final Claves claves;

    public AlumnoService(Db db, Reloj reloj, Auditoria bitacora, CuentaAlumnoService cuentas, Claves claves) {
        this.db = db;
        this.reloj = reloj;
        this.bitacora = bitacora;
        this.cuentas = cuentas;
        this.claves = claves;
    }

    /** tipoDocumento vacío = DNI. */
    public record Datos(String tipoDocumento, String dni, String nombres, String apellidos, String carrera, String condicion,
                        UUID aulaId, String telefono, String estado, LocalDate fechaAlta, BigDecimal mensualidad,
                        Integer diaPago, LocalDate cobroDesde) {
    }

    private static final String CAMPOS = """
            s.id, s.tipo_documento AS "tipoDocumento", s.dni, s.nombres, s.apellidos, s.carrera, s.condicion, s.aula_id AS "aulaId", a.nombre AS aula,
            s.telefono, s.estado, s.fecha_alta AS "fechaAlta", s.mensualidad, s.dia_pago AS "diaPago",
            s.cobro_desde AS "cobroDesde"
            """;

    public List<Map<String, Object>> listar() {
        UsuarioActual user = Actual.usuario();
        var rows = db.list("SELECT " + CAMPOS + """
                 FROM alumno s JOIN aula a ON a.id = s.aula_id
                WHERE (:todas OR s.aula_id IN (:aulas))
                ORDER BY s.apellidos, s.nombres
                """, Db.p("todas", user.todasLasAulas(), "aulas", Db.ids(user.aulas())));
        rows.forEach(r -> ocultar(r, user));
        return rows;
    }

    /** Los datos de cobro solo viajan a quien puede ver pagos. */
    private static void ocultar(Map<String, Object> row, UsuarioActual user) {
        if (!user.puede(Permiso.PAGOS_VER) && !user.puede(Permiso.ALUMNOS_GESTIONAR)) {
            row.remove("mensualidad");
            row.remove("diaPago");
            row.remove("cobroDesde");
        }
    }

    /** Quien no tiene «todas las aulas» solo cambia alumnos de las suyas; antes esto se revisaba solo al leer. */
    static void exigirAula(Object aulaId) {
        if (!Actual.usuario().veAula((UUID) aulaId)) throw ApiException.forbidden("Ese alumno no es de tus aulas");
    }

    public Map<String, Object> ficha(UUID id) {
        UsuarioActual user = Actual.usuario();
        Map<String, Object> alumno = db.require("SELECT " + CAMPOS + " FROM alumno s JOIN aula a ON a.id = s.aula_id WHERE s.id = :id",
                Db.p("id", id), "Alumno no encontrado");
        if (!user.veAula((UUID) alumno.get("aulaId"))) throw ApiException.forbidden("Ese alumno no es de tus aulas");
        ocultar(alumno, user);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("alumno", alumno);
        out.put("marcas", db.list("""
                SELECT fecha, hora, estado, origen FROM marca WHERE alumno_id = :id ORDER BY fecha DESC LIMIT 60
                """, Db.p("id", id)));
        out.put("justificaciones", db.list(
                "SELECT fecha, motivo, estado FROM justificacion WHERE alumno_id = :id ORDER BY fecha DESC LIMIT 30",
                Db.p("id", id)));
        if (user.puede(Permiso.MATADERO_VER)) {
            // Quien no gestiona mataderos solo ve notas de mataderos cerrados.
            out.put("mataderos", db.list("""
                    SELECT m.id, m.fecha, m.titulo, m.estado, h.respuestas,
                           CASE WHEN m.estado = 'CERRADO' OR NOT :aux THEN v.nota END AS nota,
                           (SELECT sum(puntos) FROM pregunta q WHERE q.matadero_id = m.id) AS maximo
                      FROM hoja_respuesta h
                      JOIN matadero m ON m.id = h.matadero_id
                      JOIN v_nota v ON v.matadero_id = h.matadero_id AND v.alumno_id = h.alumno_id
                     WHERE h.alumno_id = :id ORDER BY m.fecha DESC LIMIT 60
                    """, Db.p("id", id, "aux", !user.puede(Permiso.MATADERO_GESTIONAR))));
        }
        if (user.puede(Permiso.APODERADOS)) {
            out.put("apoderados", db.list("""
                    SELECT f.id, f.nombres, f.apellidos, f.telefono, f.parentesco FROM familiar f
                      JOIN familiar_alumno fa ON fa.familiar_id = f.id WHERE fa.alumno_id = :id ORDER BY f.apellidos
                    """, Db.p("id", id)));
        }
        if (user.puede(Permiso.PAGOS_VER)) {
            out.put("cargos", db.list("""
                    SELECT id, concepto, vence, monto, pagado, anulado FROM v_cargo WHERE alumno_id = :id ORDER BY vence DESC
                    """, Db.p("id", id)));
        }
        if (user.puede(Permiso.ALUMNOS_ACCESO) || user.puede(Permiso.ALUMNOS_GESTIONAR))
            out.put("acceso", cuentas.estado(id));
        return out;
    }

    /** Registra al alumno y crea su acceso al portal: usuario y contraseña inicial = su documento. */
    @Transactional
    public CuentaAlumnoService.Acceso crear(Datos d) {
        Datos x = validar(d);
        if (!Actual.usuario().veAula(x.aulaId())) throw ApiException.forbidden("Esa aula no está asignada a tu usuario");
        if (idPorDni(x.dni()).isPresent()) throw ApiException.conflict("Ya existe un alumno con el documento " + x.dni());
        UUID id = UUID.randomUUID();
        String hash = claves.cifrarDocumento(x.dni());
        insertar(id, x);
        bitacora.registrar("CREAR", "alumno", id, "Registró al alumno " + nombre(x), null, foto(id));
        return cuentas.generar(id, hash);
    }

    @Transactional
    public void editar(UUID id, Datos d) {
        Map<String, Object> before = foto(id);
        exigirAula(before.get("aula_id"));
        Datos x = validar(d);
        if (!Actual.usuario().veAula(x.aulaId())) throw ApiException.forbidden("Esa aula no está asignada a tu usuario");
        if (idPorDni(x.dni()).filter(other -> !other.equals(id)).isPresent())
            throw ApiException.conflict("Otro alumno ya tiene el documento " + x.dni());
        actualizar(id, x, before);
        bitacora.registrar("EDITAR", "alumno", id, "Editó al alumno " + nombre(x), before, foto(id));
    }

    @Transactional
    public void eliminar(UUID id) {
        Map<String, Object> before = foto(id);
        exigirAula(before.get("aula_id"));
        if (db.count("""
                SELECT (SELECT count(*) FROM marca WHERE alumno_id = :id) + (SELECT count(*) FROM hoja_respuesta WHERE alumno_id = :id)
                     + (SELECT count(*) FROM justificacion WHERE alumno_id = :id)
                     + (SELECT count(*) FROM pago p JOIN cargo c ON c.id = p.cargo_id WHERE c.alumno_id = :id)
                """, Db.p("id", id)) > 0)
            throw ApiException.conflict("El alumno tiene asistencias, notas o pagos. Cámbialo a «Retirada» para conservar el historial.");
        db.run("DELETE FROM alumno WHERE id = :id", Db.p("id", id));
        bitacora.registrar("ELIMINAR", "alumno", id, "Eliminó al alumno " + before.get("apellidos") + ", " + before.get("nombres"),
                before, null);
    }

    public Optional<UUID> idPorDni(String dni) {
        return db.one("SELECT id FROM alumno WHERE dni = :dni", Db.p("dni", dni)).map(r -> (UUID) r.get("id"));
    }

    Map<String, Object> foto(UUID id) {
        return db.require("""
                SELECT s.tipo_documento, s.dni, s.nombres, s.apellidos, s.carrera, s.condicion, a.nombre AS aula, s.telefono, s.estado,
                       s.fecha_alta, s.mensualidad, s.dia_pago, s.cobro_desde, s.aula_id, s.activo_desde, s.retirado_en
                  FROM alumno s JOIN aula a ON a.id = s.aula_id WHERE s.id = :id
                """, Db.p("id", id), "Alumno no encontrado");
    }

    private static String nombre(Datos d) {
        return d.apellidos() + ", " + d.nombres() + " (" + d.tipoDocumento() + " " + d.dni() + ")";
    }

    /** Normaliza y valida; la usan el formulario y la importación. */
    Datos validar(Datos d) {
        Documento.Valor documento = Documento.validar(d.tipoDocumento(), d.dni());
        String nombres = AulaService.texto(d.nombres(), 100, "Faltan los nombres");
        String apellidos = AulaService.texto(d.apellidos(), 100, "Faltan los apellidos");
        String carrera = Texto.limpio(d.carrera());
        if (carrera != null && carrera.length() > 80) throw ApiException.bad("El nombre de la carrera es demasiado largo");
        String condicion = db.one("SELECT nombre FROM condicion WHERE lower(nombre) = lower(:n)",
                        Db.p("n", Objects.toString(Texto.limpio(d.condicion()), "")))
                .map(r -> (String) r.get("nombre"))
                .orElseThrow(() -> ApiException.bad("La condición no existe. Créala en la pantalla de alumnos."));
        if (d.aulaId() == null) throw ApiException.bad("Elige el aula");
        db.require("SELECT id FROM aula WHERE id = :id", Db.p("id", d.aulaId()), "Aula no encontrada");
        String telefono = Texto.limpio(d.telefono());
        if (telefono != null && !telefono.matches("[0-9+ ()-]{6,20}")) throw ApiException.bad("El teléfono no es válido");
        String estado = d.estado() == null ? "ACTIVA" : d.estado().trim().toUpperCase();
        if (!ESTADOS.contains(estado)) throw ApiException.bad("El estado debe ser Activa, Pendiente o Retirada");
        if (d.mensualidad() != null && (d.mensualidad().signum() < 0 || d.mensualidad().compareTo(new BigDecimal("100000")) > 0))
            throw ApiException.bad("La mensualidad no es válida");
        if (d.diaPago() != null && (d.diaPago() < 1 || d.diaPago() > 31)) throw ApiException.bad("El día de pago va de 1 a 31");
        LocalDate alta = d.fechaAlta() == null ? reloj.hoy() : d.fechaAlta();
        if (alta.isAfter(reloj.hoy().plusYears(1)) || alta.getYear() < 2000) throw ApiException.bad("La fecha de alta no es válida");
        if (d.cobroDesde() != null) reloj.razonable(d.cobroDesde(), "La fecha de inicio de cobro no es válida");
        return new Datos(documento.tipo(), documento.numero(), nombres, apellidos, carrera, condicion, d.aulaId(), telefono,
                estado, alta, d.mensualidad(), d.diaPago(), d.cobroDesde());
    }

    void insertar(UUID id, Datos x) {
        var p = parametros(id, x);
        p.put("activo", "ACTIVA".equals(x.estado()) ? x.fechaAlta() : null);
        p.put("retirado", "RETIRADA".equals(x.estado()) ? reloj.hoy() : null);
        db.run("""
                INSERT INTO alumno (id, tipo_documento, dni, nombres, apellidos, carrera, condicion, aula_id, telefono, estado,
                                    fecha_alta, activo_desde, retirado_en, mensualidad, dia_pago, cobro_desde)
                VALUES (:id, :tipo, :dni, :nombres, :apellidos, :carrera, :condicion, :aula, :telefono, :estado, :alta,
                        :activo, :retirado, :mensualidad, :dia, :cobro)
                """, p);
        db.run("INSERT INTO alumno_aula (alumno_id, aula_id, desde) VALUES (:id, :aula, :alta)", p);
    }

    /** Para la importación: alta del alumno con su acceso al portal. */
    CuentaAlumnoService.Acceso insertarConAcceso(UUID id, Datos x, String hash) {
        insertar(id, x);
        return cuentas.generar(id, hash);
    }

    void actualizar(UUID id, Datos x, Map<String, Object> before) {
        var p = parametros(id, x);
        String previous = (String) before.get("estado");
        LocalDate activo = (LocalDate) before.get("activo_desde");
        LocalDate retirado = (LocalDate) before.get("retirado_en");
        if ("ACTIVA".equals(x.estado()) && !"ACTIVA".equals(previous)) {
            // Las faltas se cuentan desde la (re)activación.
            activo = reloj.hoy();
            retirado = null;
        } else if ("ACTIVA".equals(x.estado()) && x.fechaAlta().isBefore((LocalDate) before.get("fecha_alta"))
                && activo != null && activo.equals(before.get("fecha_alta"))) {
            activo = x.fechaAlta();
        } else if ("RETIRADA".equals(x.estado()) && !"RETIRADA".equals(previous)) {
            retirado = reloj.hoy();
        } else if ("PENDIENTE".equals(x.estado())) {
            activo = null;
            retirado = null;
        }
        p.put("activo", activo);
        p.put("retirado", retirado);
        db.run("""
                UPDATE alumno SET tipo_documento = :tipo, dni = :dni, nombres = :nombres, apellidos = :apellidos, carrera = :carrera,
                       condicion = :condicion, aula_id = :aula, telefono = :telefono, estado = :estado, fecha_alta = :alta,
                       activo_desde = :activo, retirado_en = :retirado, mensualidad = :mensualidad, dia_pago = :dia,
                       cobro_desde = :cobro
                 WHERE id = :id
                """, p);
        if (!x.dni().equals(before.get("dni"))) cuentas.sincronizar(id, (String) before.get("dni"), x.dni());
        // Historial de aulas: el primer tramo empieza en la fecha de alta.
        db.run("""
                UPDATE alumno_aula SET desde = :alta
                 WHERE alumno_id = :id AND desde = (SELECT min(desde) FROM alumno_aula WHERE alumno_id = :id)
                   AND NOT EXISTS (SELECT 1 FROM alumno_aula o WHERE o.alumno_id = :id
                                    AND o.desde <= :alta AND o.desde > alumno_aula.desde)
                """, p);
        if (!x.aulaId().equals(before.get("aula_id"))) {
            LocalDate from = reloj.hoy().isBefore(x.fechaAlta()) ? x.fechaAlta() : reloj.hoy();
            p.put("desde", from);
            db.run("""
                    INSERT INTO alumno_aula (alumno_id, aula_id, desde) VALUES (:id, :aula, :desde)
                    ON CONFLICT (alumno_id, desde) DO UPDATE SET aula_id = excluded.aula_id
                    """, p);
        }
    }

    private static Map<String, Object> parametros(UUID id, Datos x) {
        return Db.p("id", id, "tipo", x.tipoDocumento(), "dni", x.dni(), "nombres", x.nombres(), "apellidos", x.apellidos(), "carrera", x.carrera(),
                "condicion", x.condicion(), "aula", x.aulaId(), "telefono", x.telefono(), "estado", x.estado(),
                "alta", x.fechaAlta(), "mensualidad", x.mensualidad(), "dia", x.diaPago(), "cobro", x.cobroDesde());
    }
}
