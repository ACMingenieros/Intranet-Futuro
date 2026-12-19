package pe.academiafuturo.siga.service;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.academiafuturo.siga.common.*;
import pe.academiafuturo.siga.security.Actual;

/** Datos ficticios para probar el sistema. Todo queda marcado como demo y se puede quitar. */
@Service
public class DemoService {
    private static final String[] NOMBRES = {"Ana Lucía", "Bruno", "Camila", "Diego Alonso", "Elena", "Fabricio", "Gabriela",
            "Hugo", "Iris", "Joaquín", "Karla", "Leonel", "Micaela", "Nicolás", "Olenka", "Piero", "Rosa María", "Sebastián"};
    private static final String[] APELLIDOS = {"Prueba", "Ejemplo", "Ficticio", "Muestra", "Ensayo", "Modelo", "Simulado",
            "Inventado", "Demostración"};
    private final Db db;
    private final Reloj reloj;
    private final Auditoria bitacora;
    private final PagoService pagos;
    @Value("${siga.demo.habilitado:false}")
    private boolean habilitado;

    public DemoService(Db db, Reloj reloj, Auditoria bitacora, PagoService pagos) {
        this.db = db;
        this.reloj = reloj;
        this.bitacora = bitacora;
        this.pagos = pagos;
    }

    public Map<String, Object> estado() {
        return Map.of("hayDemo", db.count("""
                        SELECT (SELECT count(*) FROM alumno WHERE demo) + (SELECT count(*) FROM aula WHERE demo)
                        """, Db.p()) > 0,
                "puedeCargar", db.count("""
                        SELECT (SELECT count(*) FROM alumno) + (SELECT count(*) FROM aula)
                        """, Db.p()) == 0);
    }

    @Transactional
    public void cargar() {
        if (!habilitado) throw ApiException.forbidden("Los datos de prueba están desactivados en esta instalación");
        if (!(Boolean) estado().get("puedeCargar"))
            throw ApiException.conflict("Los datos de ejemplo solo se cargan en un sistema sin aulas ni alumnos");
        Random random = new Random(7);
        LocalDate today = reloj.hoy();
        UUID user = Actual.usuario().id();
        UUID cycle = UUID.randomUUID();
        db.run("INSERT INTO ciclo_academico (id, nombre, inicio, fin, demo) VALUES (:id, 'Ciclo de ejemplo', :i, :f, TRUE)",
                Db.p("id", cycle, "i", today.minusMonths(2), "f", today.plusMonths(3)));
        List<UUID> rooms = new ArrayList<>();
        String[][] roomData = {{"EJEMPLO Mañana A - Local Centro", "08:00"}, {"EJEMPLO Mañana B - Local Centro", "08:00"},
                {"EJEMPLO Tarde A - Local Norte", "15:00"}};
        for (String[] r : roomData) {
            UUID id = UUID.randomUUID();
            rooms.add(id);
            db.run("INSERT INTO aula (id, nombre, ciclo_id, hora_entrada, demo) VALUES (:id, :n, :c, :h, TRUE)",
                    Db.p("id", id, "n", r[0], "c", cycle, "h", LocalTime.parse(r[1])));
        }
        // Sin calendario no se abre el panel ni se cuentan faltas: el ejemplo trae clases de lunes a sábado.
        for (int r = 0; r < rooms.size(); r++) {
            LocalTime start = LocalTime.parse(roomData[r][1]);
            for (int dia = 1; dia <= 6; dia++)
                db.run("""
                        INSERT INTO calendario_clase (id, aula_id, dia_semana, fecha_inicio, fecha_fin, hora_inicio, hora_fin)
                        VALUES (:id, :aula, :dia, :desde, :hasta, :inicio, :fin)
                        """, Db.p("id", UUID.randomUUID(), "aula", rooms.get(r), "dia", dia, "desde", today.minusMonths(2).withDayOfMonth(1),
                        "hasta", today.plusMonths(3), "inicio", start, "fin", start.plusHours(5)));
        }
        String[] careers = {"Ingeniería de Sistemas e Informática", "Medicina Humana", "Derecho", "Enfermería", "Contabilidad"};
        String[] conditions = {"CPU", "Pre", "Colegiales"};
        List<UUID> students = new ArrayList<>();
        List<UUID> studentRoom = new ArrayList<>();
        LocalDate joined = today.minusMonths(2).withDayOfMonth(1);
        for (int i = 0; i < 36; i++) {
            UUID id = UUID.randomUUID();
            UUID room = rooms.get(i % 3);
            students.add(id);
            studentRoom.add(room);
            // DNI que empiezan en 000: no corresponden a personas reales.
            var p = Db.p("id", id, "dni", String.format("%08d", 1001 + i), "n", NOMBRES[i % NOMBRES.length],
                    "a", APELLIDOS[i % APELLIDOS.length] + " " + APELLIDOS[(i / 3 + 4) % APELLIDOS.length],
                    "c", careers[i % careers.length], "k", conditions[i % 3], "aula", room, "alta", joined);
            db.run("""
                    INSERT INTO alumno (id, dni, nombres, apellidos, carrera, condicion, aula_id, estado, fecha_alta,
                                        activo_desde, mensualidad, dia_pago, demo)
                    VALUES (:id, :dni, :n, :a, :c, :k, :aula, 'ACTIVA', :alta, :alta, 250, 5, TRUE)
                    """, p);
            db.run("INSERT INTO alumno_aula (alumno_id, aula_id, desde) VALUES (:id, :aula, :alta)", p);
        }
        LocalDate day = today.minusDays(1);
        for (int days = 0; days < 8; day = day.minusDays(1)) {
            if (day.getDayOfWeek() == DayOfWeek.SUNDAY) continue;
            days++;
            for (int i = 0; i < students.size(); i++) {
                int dice = random.nextInt(100);
                if (dice < 10) continue;
                boolean late = dice < 25;
                LocalTime entry = LocalTime.parse(roomData[i % 3][1]);
                db.run("""
                        INSERT INTO marca (id, alumno_id, aula_id, fecha, hora, estado, origen, registrado_por)
                        VALUES (:id, :s, :r, :f, :h, :e, 'PANEL', :u)
                        """, Db.p("id", UUID.randomUUID(), "s", students.get(i), "r", studentRoom.get(i), "f", day,
                        "h", late ? entry.plusMinutes(11 + random.nextInt(20)) : entry.minusMinutes(random.nextInt(20)),
                        "e", late ? "TARDANZA" : "ASISTIO", "u", user));
            }
        }
        List<UUID> courses = db.list("SELECT id FROM curso WHERE activo ORDER BY nombre LIMIT 6").stream()
                .map(r -> (UUID) r.get("id")).toList();
        for (int m = 0; m < 3; m++) {
            UUID exam = UUID.randomUUID();
            LocalDate date = today.minusDays(3 - m);
            db.run("""
                    INSERT INTO matadero (id, fecha, titulo, estado, creado_por, demo)
                    VALUES (:id, :f, :t, :e, :u, TRUE)
                    """, Db.p("id", exam, "f", date, "t", "EJEMPLO Matadero " + (m + 1),
                    "e", m == 2 ? "ABIERTO" : "CERRADO", "u", user));
            int total = 2 + m;
            StringBuilder key = new StringBuilder();
            for (int q = 1; q <= total; q++) {
                char correct = (char) ('A' + random.nextInt(5));
                key.append(correct);
                db.run("""
                        INSERT INTO pregunta (matadero_id, numero, curso_id, correcta, puntos, penalidad)
                        VALUES (:m, :n, :c, :k, :p, 0)
                        """, Db.p("m", exam, "n", q, "c", courses.get((m + (q > total / 2 ? 1 : 0)) % courses.size()),
                        "k", String.valueOf(correct), "p", new BigDecimal("4")));
            }
            for (int i = 0; i < students.size() - (m == 2 ? 24 : 3); i++) {
                StringBuilder answers = new StringBuilder();
                for (int q = 0; q < total; q++) {
                    int dice = random.nextInt(100);
                    answers.append(dice < 55 ? key.charAt(q) : dice < 90 ? (char) ('A' + random.nextInt(5)) : '-');
                }
                if (answers.toString().matches("-+")) answers.setCharAt(0, 'A');
                db.run("INSERT INTO hoja_respuesta (matadero_id, alumno_id, respuestas, actualizado_por) VALUES (:m, :a, :r, :u)",
                        Db.p("m", exam, "a", students.get(i), "r", answers.toString(), "u", user));
            }
        }
        pagos.generar();
        // Una parte paga, para que el listado de deudores tenga de ambos casos.
        var charges = db.list("""
                SELECT c.id, c.monto, c.vence FROM cargo c JOIN alumno s ON s.id = c.alumno_id
                 WHERE s.demo AND c.vence <= :hoy ORDER BY s.dni, c.vence
                """, Db.p("hoy", today));
        for (int i = 0; i < charges.size(); i++) {
            if (i % 7 >= 5) continue;
            var c = charges.get(i);
            db.run("""
                    INSERT INTO pago (id, cargo_id, fecha, monto, medio, referencia, registrado_por)
                    VALUES (:id, :c, :f, :m, 'Efectivo', 'EJEMPLO', :u)
                    """, Db.p("id", UUID.randomUUID(), "c", c.get("id"), "f", c.get("vence"), "m", c.get("monto"), "u", user));
        }
        bitacora.registrar("CREAR", "sistema", null, "Cargó los datos de ejemplo (ficticios)");
    }

    /** Quita lo marcado como demo, incluidos sus pagos, marcas y notas. */
    @Transactional
    public void quitar() {
        if (!(Boolean) estado().get("hayDemo")) throw ApiException.conflict("No hay datos de ejemplo");
        db.run("DELETE FROM matadero WHERE demo", Db.p());
        db.run("DELETE FROM alumno WHERE demo", Db.p());
        // Un aula de ejemplo que ya tenga datos reales se conserva.
        List<UUID> libres = db.list("""
                SELECT a.id FROM aula a WHERE a.demo
                   AND NOT EXISTS (SELECT 1 FROM alumno s WHERE s.aula_id = a.id)
                   AND NOT EXISTS (SELECT 1 FROM alumno_aula h WHERE h.aula_id = a.id)
                   AND NOT EXISTS (SELECT 1 FROM marca m WHERE m.aula_id = a.id)
                   AND NOT EXISTS (SELECT 1 FROM matadero_aula x WHERE x.aula_id = a.id)
                """, Db.p()).stream().map(r -> (UUID) r.get("id")).toList();
        var p = Db.p("ids", Db.ids(libres));
        db.run("DELETE FROM calendario_clase WHERE aula_id IN (:ids)", p);
        db.run("DELETE FROM calendario_sin_clase WHERE aula_id IN (:ids)", p);
        db.run("DELETE FROM aula WHERE id IN (:ids)", p);
        db.run("UPDATE aula SET demo = FALSE WHERE demo", Db.p());
        db.run("DELETE FROM ciclo_academico c WHERE c.demo AND NOT EXISTS (SELECT 1 FROM aula a WHERE a.ciclo_id = c.id)", Db.p());
        db.run("UPDATE ciclo_academico SET demo = FALSE WHERE demo", Db.p());
        bitacora.registrar("ELIMINAR", "sistema", null, "Quitó los datos de ejemplo");
    }
}
