package pe.academiafuturo.siga.service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import pe.academiafuturo.siga.common.Db;
import pe.academiafuturo.siga.common.Reloj;
import pe.academiafuturo.siga.security.Actual;
import pe.academiafuturo.siga.security.Permiso;
import pe.academiafuturo.siga.security.UsuarioActual;

/** Avisos para la campana de arriba a la derecha, según el rol de quien ingresa. */
@Service
public class NotificacionService {
    private final Db db;
    private final Reloj reloj;
    private final PagoService pagos;

    public NotificacionService(Db db, Reloj reloj, PagoService pagos) {
        this.db = db;
        this.reloj = reloj;
        this.pagos = pagos;
    }

    public List<Map<String, Object>> listar() {
        UsuarioActual user = Actual.usuario();
        LocalDate hoy = reloj.hoy();
        List<Map<String, Object>> items = new ArrayList<>();

        if (!user.aulas().isEmpty()) {
            for (Map<String, Object> h : db.list("""
                    SELECT a.nombre AS aula, h.hora_inicio AS "horaInicio"
                      FROM calendario_clase h JOIN aula a ON a.id = h.aula_id
                     WHERE h.aula_id IN (:aulas) AND h.dia_semana = :dia AND :hoy BETWEEN h.fecha_inicio AND h.fecha_fin AND h.hora_fin >= :ahora
                       AND NOT EXISTS (SELECT 1 FROM calendario_sin_clase x WHERE x.aula_id=h.aula_id AND x.fecha=:hoy)
                     ORDER BY "horaInicio"
                    """, Db.p("aulas", Db.ids(user.aulas()), "dia", hoy.getDayOfWeek().getValue(), "hoy", hoy, "ahora", reloj.hora()))) {
                items.add(Map.of("tipo", "CLASE",
                        "texto", "Hoy hay clases en " + h.get("aula") + ", desde las " + h.get("horaInicio")));
            }
        }

        if (user.puede(Permiso.ASISTENCIA_VER)) {
            for (Map<String, Object> a : db.list("""
                    SELECT a.nombre AS aula FROM aula a
                     WHERE (CAST(:todas AS boolean) OR a.id IN (:aulas))
                       AND lista_cerrada(a.id, :hoy)
                       AND NOT EXISTS (SELECT 1 FROM marca m WHERE m.aula_id = a.id AND m.fecha = :hoy)
                     ORDER BY a.nombre
                    """, Db.p("todas", user.todasLasAulas(), "aulas", Db.ids(user.aulas()), "hoy", hoy))) {
                items.add(Map.of("tipo", "LISTA_SIN_TOMAR", "texto", "Hoy no se tomó la lista de " + a.get("aula")));
            }
        }

        // Sin clases programadas el panel no abre: se avisa antes de que el periodo termine.
        if (user.puede(Permiso.HORARIOS_GESTIONAR)) {
            DateTimeFormatter dmy = DateTimeFormatter.ofPattern("dd/MM/yyyy");
            for (Map<String, Object> a : db.list("""
                    SELECT a.nombre AS aula, max(h.fecha_fin) AS fin
                      FROM aula a LEFT JOIN calendario_clase h ON h.aula_id = a.id
                     WHERE a.activa AND (CAST(:todas AS boolean) OR a.id IN (:aulas))
                       AND EXISTS (SELECT 1 FROM alumno s WHERE s.aula_id = a.id AND s.estado = 'ACTIVA')
                     GROUP BY a.id, a.nombre
                    HAVING max(h.fecha_fin) IS NULL OR max(h.fecha_fin) <= :limite
                     ORDER BY a.nombre
                    """, Db.p("todas", user.todasLasAulas(), "aulas", Db.ids(user.aulas()), "limite", hoy.plusDays(7)))) {
                LocalDate fin = (LocalDate) a.get("fin");
                if (fin == null || fin.isBefore(hoy))
                    items.add(Map.of("tipo", "CALENDARIO_VACIO", "texto", a.get("aula") + " no tiene clases programadas: el panel no abrirá"));
                else
                    items.add(Map.of("tipo", "CALENDARIO_VENCE", "texto", "Las clases de " + a.get("aula") + " terminan el "
                            + dmy.format(fin) + ": programa el siguiente periodo"));
            }
        }

        if (user.puede(Permiso.PAGOS_VER)) {
            Map<String, Object> avisos = pagos.avisos();
            if (!Boolean.TRUE.equals(avisos.get("configurada")))
                items.add(Map.of("tipo", "MENSUALIDAD_SIN_CONFIGURAR",
                        "texto", "La mensualidad no está configurada: no se generan cobros"));
            int vencidos = ((List<?>) avisos.get("vencidos")).size();
            if (vencidos > 0)
                items.add(Map.of("tipo", "DEUDORES", "texto", vencidos + " alumnos con cuotas vencidas"));
        }
        return items;
    }
}
