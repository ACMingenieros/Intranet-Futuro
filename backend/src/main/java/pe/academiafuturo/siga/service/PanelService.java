package pe.academiafuturo.siga.service;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.academiafuturo.siga.common.*;
import pe.academiafuturo.siga.security.*;

/** Pantalla de marcado que el auxiliar deja a la vista de los alumnos. */
@Service
public class PanelService {
    private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm");
    private final Db db;
    private final Reloj reloj;
    private final Claves claves;
    private final Intentos intentos;
    private final Auditoria bitacora;
    private final FotoService fotos;

    public PanelService(Db db, Reloj reloj, Claves claves, Intentos intentos, Auditoria bitacora, FotoService fotos) {
        this.fotos = fotos;
        this.db = db;
        this.reloj = reloj;
        this.claves = claves;
        this.intentos = intentos;
        this.bitacora = bitacora;
    }

    /** resultado: ASISTIO, TARDANZA, YA_MARCADO, NO_ENCONTRADO, NO_ACTIVO. */
    public record Marcado(String resultado, UUID alumnoId, String nombre, String estado, String fecha, String hora, String aula) {
    }

    /**
     * Abrir el panel exige la contraseña del auxiliar: una sesión desatendida no basta.
     * Con el panel bloqueado por falta de uso reabre las mismas aulas, sin importar cuáles se pidan.
     */
    @Transactional
    public void abrir(List<UUID> aulaIds, String clave) {
        UsuarioActual user = Actual.usuario();
        if (!user.concedidos().contains(Permiso.PANEL)) throw ApiException.forbidden("Tu usuario ya no puede abrir el panel. Ciérralo con tu contraseña.");
        Set<UUID> chosen = new LinkedHashSet<>(user.enPanel() ? user.panelAulas() : aulaIds == null ? List.<UUID>of() : aulaIds);
        if (user.enPanel()) chosen.retainAll(user.aulas());
        if (chosen.isEmpty()) throw ApiException.bad("Elige al menos un aula");
        if (!user.aulas().containsAll(chosen)) throw ApiException.forbidden("Solo puedes abrir aulas asignadas a tu usuario");
        if (db.count("SELECT count(*) FROM aula WHERE id IN (:aulas) AND hay_clase(id,:hoy)",
                Db.p("aulas", Db.ids(chosen), "hoy", reloj.hoy())) == 0)
            throw ApiException.conflict("Hoy no hay clases programadas en las aulas elegidas, así que el panel no puede abrirse. Pide a la oficina que revise el Calendario de clases.");
        verificarClave(user, clave);
        db.run("UPDATE sesion_renovacion SET panel_aulas = :aulas, panel_ultimo = now() WHERE id = :id",
                Db.p("aulas", chosen.stream().map(UUID::toString).collect(Collectors.joining(",")), "id", user.sesionId()));
        bitacora.registrar("PANEL_ABRIR", "panel", user.sesionId(), "Abrió el panel de marcado: " + nombres(chosen));
    }

    /** Aulas del auxiliar con su clase de hoy, para elegir cuáles abrir en el panel. */
    public List<Map<String, Object>> aulasHoy() {
        UsuarioActual user = Actual.usuario();
        return db.list("""
                SELECT a.id, a.nombre, hay_clase(a.id, :hoy) AS "hayClase",
                       (SELECT string_agg(to_char(h.hora_inicio, 'HH24:MI') || '–' || to_char(h.hora_fin, 'HH24:MI'), ', ' ORDER BY h.hora_inicio)
                          FROM calendario_clase h WHERE h.aula_id = a.id AND h.dia_semana = :dia AND :hoy BETWEEN h.fecha_inicio AND h.fecha_fin) AS horario,
                       EXISTS (SELECT 1 FROM calendario_sin_clase x WHERE x.aula_id = a.id AND x.fecha = :hoy) AS "sinClases"
                  FROM aula a WHERE a.id IN (:aulas) ORDER BY a.nombre
                """, Db.p("hoy", reloj.hoy(), "dia", reloj.hoy().getDayOfWeek().getValue(), "aulas", Db.ids(user.aulas())));
    }

    @Transactional
    public void salir(String clave) {
        UsuarioActual user = Actual.usuario();
        verificarClave(user, clave);
        db.run("UPDATE sesion_renovacion SET panel_aulas = NULL, panel_ultimo = NULL WHERE id = :id",
                Db.p("id", user.sesionId()));
        bitacora.registrar("PANEL_SALIR", "panel", user.sesionId(), "Cerró el panel de marcado");
    }

    /** Lista visible en el panel: no incluye documentos ni teléfonos. */
    public Map<String, Object> estado() {
        var aulas = abiertas();
        var alumnos = db.list("""
                SELECT s.id, s.nombres, s.apellidos, a.nombre AS aula, m.estado, m.hora
                  FROM alumno s JOIN aula a ON a.id = s.aula_id
                  LEFT JOIN marca m ON m.alumno_id = s.id AND m.fecha = :hoy
                 WHERE s.estado = 'ACTIVA' AND s.aula_id IN (:aulas)
                 ORDER BY s.apellidos, s.nombres
                """, Db.p("hoy", reloj.hoy(), "aulas", Db.ids(aulas)));
        var info = db.list("""
                SELECT id, nombre, hora_entrada AS "horaEntrada", tolerancia_min AS "toleranciaMin"
                  FROM aula WHERE id IN (:aulas) ORDER BY nombre
                """, Db.p("aulas", Db.ids(aulas)));
        return Map.of("ahora", reloj.ahora(), "fecha", reloj.hoy(), "hora", reloj.hora().format(HM),
                "aulas", info, "alumnos", alumnos);
    }

    /**
     * Marca al alumno con su documento. Cualquier alumno que no esté en las aulas abiertas
     * responde igual que uno inexistente: el panel no revela qué documentos pertenecen al colegio.
     */
    @Transactional
    public Marcado marcar(String documento) {
        String dni = Documento.buscable(documento);
        if (dni == null) throw ApiException.bad("Escribe tu documento");
        UsuarioActual user = Actual.usuario();
        db.run("UPDATE sesion_renovacion SET panel_ultimo = now() WHERE id = :id", Db.p("id", user.sesionId()));
        var today = reloj.hoy();
        LocalTime now = reloj.hora().truncatedTo(ChronoUnit.MINUTES);
        String fecha = today.toString();
        String hora = now.format(HM);
        var found = db.one("""
                SELECT s.id, s.nombres, s.apellidos, s.estado, s.aula_id AS "aulaId", a.nombre AS aula,
                       a.hora_entrada AS entrada, a.tolerancia_min AS tolerancia
                  FROM alumno s JOIN aula a ON a.id = s.aula_id WHERE s.dni = :dni
                """, Db.p("dni", dni));
        if (found.isEmpty() || !abiertas().contains((UUID) found.get().get("aulaId")))
            return new Marcado("NO_ENCONTRADO", null, null, null, fecha, hora, null);
        Map<String, Object> s = found.get();
        String nombre = (Texto.primerNombre((String) s.get("nombres")) + " "
                + Texto.primerApellido((String) s.get("apellidos"))).trim();
        String aula = (String) s.get("aula");
        if (!"ACTIVA".equals(s.get("estado"))) return new Marcado("NO_ACTIVO", (UUID) s.get("id"), nombre, null, fecha, hora, aula);
        LocalTime entrada = LocalTime.parse((String) s.get("entrada"));
        LocalTime limit = entrada.plusMinutes(((Number) s.get("tolerancia")).longValue());
        // Si la suma pasa de medianoche, no hay tardanza posible ese día.
        boolean late = !limit.isBefore(entrada) && now.isAfter(limit);
        String estado = late ? "TARDANZA" : "ASISTIO";
        var p = Db.p("id", UUID.randomUUID(), "alumno", s.get("id"), "aula", s.get("aulaId"), "fecha", today,
                "hora", now, "estado", estado, "user", user.id());
        int inserted = db.run("""
                INSERT INTO marca (id, alumno_id, aula_id, fecha, hora, estado, origen, registrado_por)
                VALUES (:id, :alumno, :aula, :fecha, :hora, :estado, 'PANEL', :user)
                ON CONFLICT (alumno_id, fecha) DO NOTHING
                """, p);
        if (inserted == 0) {
            var previous = db.require("SELECT estado, hora FROM marca WHERE alumno_id = :alumno AND fecha = :fecha", p,
                    "Marca no encontrada");
            return new Marcado("YA_MARCADO", (UUID) s.get("id"), nombre, (String) previous.get("estado"), fecha,
                    (String) previous.get("hora"), aula);
        }
        bitacora.registrar("MARCAR", "asistencia", s.get("id"),
                s.get("apellidos") + ", " + s.get("nombres") + " marcó " + estado + " a las " + hora + " (" + aula + ")");
        return new Marcado(estado, (UUID) s.get("id"), nombre, estado, fecha, hora, aula);
    }

    /** Foto de un alumno, solo si su aula está abierta en este panel. */
    public java.util.Optional<byte[]> foto(UUID alumnoId) {
        var fila = db.require("SELECT aula_id AS \"aulaId\" FROM alumno WHERE id = :id", Db.p("id", alumnoId), "Alumno no encontrado");
        if (!abiertas().contains((UUID) fila.get("aulaId"))) throw ApiException.forbidden("Ese alumno no es de un aula abierta en el panel");
        return fotos.leer(alumnoId);
    }

    private void verificarClave(UsuarioActual user, String clave) {
        String key = "panel|" + user.sesionId();
        intentos.reservar(key);
        String hash = (String) db.require("SELECT password_hash AS hash FROM usuario WHERE id = :id",
                Db.p("id", user.id()), "Usuario no encontrado").get("hash");
        if (!claves.coincide(clave, hash)) throw ApiException.bad("Contraseña incorrecta");
        intentos.exito(key);
    }

    /** Aulas del panel que siguen asignadas al auxiliar. */
    private Set<UUID> abiertas() {
        UsuarioActual user = Actual.usuario();
        Set<UUID> open = new LinkedHashSet<>(user.panelAulas());
        open.retainAll(user.aulas());
        if (open.isEmpty()) return open;
        return db.list("SELECT id FROM aula WHERE id IN (:aulas) AND hay_clase(id,:hoy)",
                        Db.p("aulas", Db.ids(open), "hoy", reloj.hoy())).stream()
                .map(row -> (UUID) row.get("id"))
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private String nombres(Set<UUID> aulas) {
        return db.list("SELECT nombre FROM aula WHERE id IN (:aulas) ORDER BY nombre", Db.p("aulas", Db.ids(aulas)))
                .stream().map(r -> (String) r.get("nombre")).collect(Collectors.joining(", "));
    }
}
