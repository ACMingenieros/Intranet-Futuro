package pe.academiafuturo.siga.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.academiafuturo.siga.common.*;
import pe.academiafuturo.siga.security.Actual;

@Service
public class PagoService {
    private static final BigDecimal MAXIMO = new BigDecimal("100000");
    private final Db db;
    private final Reloj reloj;
    private final Auditoria bitacora;

    public PagoService(Db db, Reloj reloj, Auditoria bitacora) {
        this.db = db;
        this.reloj = reloj;
        this.bitacora = bitacora;
    }

    public record Ajustes(BigDecimal mensualidad, Integer diaPago, Integer diasAviso) {
    }

    public record Cargo(UUID alumnoId, String concepto, BigDecimal monto, LocalDate vence, String motivo) {
    }

    public record Pago(BigDecimal monto, LocalDate fecha, String medio, String referencia) {
    }

    public Map<String, Object> ajustes() {
        return db.require("""
                SELECT mensualidad, dia_pago AS "diaPago", dias_aviso AS "diasAviso" FROM ajustes WHERE id = 1
                """, Db.p(), "Faltan los ajustes");
    }

    @Transactional
    public void guardarAjustes(Ajustes d) {
        monto(d.mensualidad(), true);
        if (d.diaPago() == null || d.diaPago() < 1 || d.diaPago() > 31) throw ApiException.bad("El día de pago va de 1 a 31");
        if (d.diasAviso() == null || d.diasAviso() < 0 || d.diasAviso() > 60) throw ApiException.bad("Los días de aviso van de 0 a 60");
        var before = ajustes();
        db.run("UPDATE ajustes SET mensualidad = :m, dia_pago = :d, dias_aviso = :a WHERE id = 1",
                Db.p("m", d.mensualidad(), "d", d.diaPago(), "a", d.diasAviso()));
        bitacora.registrar("EDITAR", "ajustes", 1, "Cambió la configuración de mensualidades", before, d);
    }

    /**
     * Crea las mensualidades que faltan hasta hoy + días de aviso. Se puede repetir sin duplicar:
     * hay una sola por alumno y mes. No toca las ya creadas.
     */
    @Transactional
    public int generar() {
        var settings = ajustes();
        LocalDate horizon = reloj.hoy().plusDays(((Number) settings.get("diasAviso")).longValue());
        var students = db.list("""
                SELECT id, coalesce(mensualidad, :mensualidad) AS monto, coalesce(dia_pago, :dia) AS dia,
                       greatest(coalesce(cobro_desde, fecha_alta), activo_desde) AS desde
                  FROM alumno WHERE estado = 'ACTIVA' AND coalesce(mensualidad, :mensualidad) > 0
                """, Db.p("mensualidad", settings.get("mensualidad"), "dia", settings.get("diaPago")));
        var existing = new HashSet<String>();
        db.list("SELECT alumno_id AS a, periodo FROM cargo WHERE periodo IS NOT NULL")
                .forEach(r -> existing.add(r.get("a") + "|" + r.get("periodo")));
        int created = 0;
        for (var s : students) {
            LocalDate from = (LocalDate) s.get("desde");
            if (from.isBefore(reloj.hoy().minusYears(2))) from = reloj.hoy().minusYears(2);
            int day = ((Number) s.get("dia")).intValue();
            for (YearMonth month = YearMonth.from(from); !month.isAfter(YearMonth.from(horizon)); month = month.plusMonths(1)) {
                LocalDate due = month.atDay(Math.min(day, month.lengthOfMonth()));
                if (due.isBefore(from) || due.isAfter(horizon) || existing.contains(s.get("id") + "|" + month)) continue;
                String name = month.getMonth().getDisplayName(TextStyle.FULL, Locale.of("es", "PE"));
                created += db.run("""
                        INSERT INTO cargo (id, alumno_id, periodo, concepto, vence, monto)
                        VALUES (:id, :alumno, :periodo, :concepto, :vence, :monto) ON CONFLICT (alumno_id, periodo) DO NOTHING
                        """, Db.p("id", UUID.randomUUID(), "alumno", s.get("id"), "periodo", month.toString(),
                        "concepto", "Mensualidad " + name + " " + month.getYear(), "vence", due, "monto", s.get("monto")));
            }
        }
        if (created > 0) bitacora.registrar("GENERAR", "cargo", null, "Se generaron " + created + " mensualidades");
        return created;
    }

    public List<Map<String, Object>> cargos() {
        return db.list("""
                SELECT c.id, c.alumno_id AS "alumnoId", s.dni, s.nombres, s.apellidos, a.nombre AS aula, s.aula_id AS "aulaId",
                       s.telefono, c.periodo, c.concepto, c.vence, c.monto, c.pagado, c.monto - c.pagado AS saldo,
                       c.motivo_anulacion AS "motivoAnulacion",
                       CASE WHEN c.anulado THEN 'ANULADO' WHEN c.pagado >= c.monto THEN 'PAGADO'
                            WHEN c.vence < :hoy THEN 'VENCIDO' WHEN c.pagado > 0 THEN 'PARCIAL' ELSE 'PENDIENTE' END AS estado
                  FROM v_cargo c JOIN alumno s ON s.id = c.alumno_id JOIN aula a ON a.id = s.aula_id
                 ORDER BY c.vence DESC, s.apellidos, s.nombres
                """, Db.p("hoy", reloj.hoy()));
    }

    /** Alumnos con saldo vencido o por vencer dentro del plazo de aviso. */
    public Map<String, Object> avisos() {
        int days = ((Number) ajustes().get("diasAviso")).intValue();
        String sql = """
                SELECT s.id AS "alumnoId", s.dni, s.nombres, s.apellidos, s.telefono, a.nombre AS aula, s.aula_id AS "aulaId",
                       count(*) AS cuotas, sum(c.monto - c.pagado) AS saldo, min(c.vence) AS vence
                  FROM v_cargo c JOIN alumno s ON s.id = c.alumno_id JOIN aula a ON a.id = s.aula_id
                 WHERE NOT c.anulado AND c.pagado < c.monto AND c.vence >= :desde AND c.vence <= :hasta
                 GROUP BY s.id, a.nombre ORDER BY min(c.vence), s.apellidos
                """;
        LocalDate today = reloj.hoy();
        var overdue = db.list(sql, Db.p("desde", LocalDate.of(2000, 1, 1), "hasta", today.minusDays(1)));
        var upcoming = db.list(sql, Db.p("desde", today, "hasta", today.plusDays(days)));
        boolean configurada = ((Number) ajustes().get("mensualidad")).doubleValue() > 0;
        return Map.of("vencidos", overdue, "porVencer", upcoming, "diasAviso", days, "configurada", configurada);
    }

    public List<Map<String, Object>> pagosDe(UUID cargoId) {
        return db.list("""
                SELECT p.id, p.fecha, p.monto, p.medio, p.referencia, u.nombre AS "registradoPor", p.creado_en AS "creadoEn",
                       p.anulado_en AS "anuladoEn", x.nombre AS "anuladoPor", p.motivo_anulacion AS "motivoAnulacion"
                  FROM pago p LEFT JOIN usuario u ON u.id = p.registrado_por LEFT JOIN usuario x ON x.id = p.anulado_por
                 WHERE p.cargo_id = :id ORDER BY p.creado_en
                """, Db.p("id", cargoId));
    }

    /** Cargo manual (matrícula, material u otro concepto). */
    @Transactional
    public UUID crearCargo(Cargo d) {
        Map<String, Object> s = db.require("SELECT apellidos, nombres FROM alumno WHERE id = :id",
                Db.p("id", d.alumnoId()), "Elige el alumno");
        String concept = AulaService.texto(d.concepto(), 120, "Escribe el concepto");
        monto(d.monto(), false);
        if (d.vence() == null) throw ApiException.bad("Indica la fecha de vencimiento");
        reloj.razonable(d.vence(), "La fecha de vencimiento no es válida");
        UUID id = UUID.randomUUID();
        db.run("INSERT INTO cargo (id, alumno_id, concepto, vence, monto) VALUES (:id, :a, :c, :v, :m)",
                Db.p("id", id, "a", d.alumnoId(), "c", concept, "v", d.vence(), "m", d.monto()));
        bitacora.registrar("CREAR", "cargo", id, "Creó el cargo «" + concept + "» de S/ " + d.monto() + " a "
                + s.get("apellidos") + ", " + s.get("nombres"), null, foto(id));
        return id;
    }

    @Transactional
    public void editarCargo(UUID id, Cargo d) {
        var before = bloquear(id);
        if ((Boolean) before.get("anulado")) throw ApiException.conflict("El cargo está anulado");
        String concept = AulaService.texto(d.concepto(), 120, "Escribe el concepto");
        monto(d.monto(), false);
        if (d.vence() == null) throw ApiException.bad("Indica la fecha de vencimiento");
        reloj.razonable(d.vence(), "La fecha de vencimiento no es válida");
        String reason = AulaService.texto(d.motivo(), 300, "Escribe el motivo del cambio");
        if (d.monto().compareTo((BigDecimal) before.get("pagado")) < 0)
            throw ApiException.bad("El monto no puede ser menor que lo ya pagado");
        db.run("UPDATE cargo SET concepto = :c, vence = :v, monto = :m WHERE id = :id",
                Db.p("id", id, "c", concept, "v", d.vence(), "m", d.monto()));
        bitacora.registrar("EDITAR", "cargo", id, "Cambió el cargo «" + concept + "» de " + before.get("alumno")
                + ". Motivo: " + reason, before, foto(id));
    }

    @Transactional
    public void anularCargo(UUID id, boolean anular, String motivo) {
        var before = bloquear(id);
        String reason = AulaService.texto(motivo, 300, "Escribe el motivo");
        if (anular == (Boolean) before.get("anulado")) return;
        if (anular && ((BigDecimal) before.get("pagado")).signum() > 0)
            throw ApiException.conflict("El cargo tiene pagos. Anula primero los pagos.");
        db.run("UPDATE cargo SET anulado = :x, motivo_anulacion = :m WHERE id = :id",
                Db.p("id", id, "x", anular, "m", anular ? reason : null));
        bitacora.registrar(anular ? "ANULAR" : "EDITAR", "cargo", id, (anular ? "Anuló" : "Restauró") + " el cargo «"
                + before.get("concepto") + "» de " + before.get("alumno") + ". Motivo: " + reason, before, foto(id));
    }

    @Transactional
    public UUID pagar(UUID cargoId, Pago d) {
        var cargo = bloquear(cargoId);
        if ((Boolean) cargo.get("anulado")) throw ApiException.conflict("El cargo está anulado");
        monto(d.monto(), false);
        BigDecimal balance = ((BigDecimal) cargo.get("monto")).subtract((BigDecimal) cargo.get("pagado"));
        if (d.monto().compareTo(balance) > 0) throw ApiException.bad("El pago supera el saldo pendiente (S/ " + balance + ")");
        LocalDate date = d.fecha() == null ? reloj.hoy() : d.fecha();
        if (date.isAfter(reloj.hoy())) throw ApiException.bad("La fecha de pago no puede ser futura");
        String method = AulaService.texto(d.medio(), 30, "Elige el medio de pago");
        String reference = Texto.limpio(d.referencia());
        if (reference != null && reference.length() > 80) throw ApiException.bad("La referencia es demasiado larga");
        UUID id = UUID.randomUUID();
        var p = Db.p("id", id, "cargo", cargoId, "fecha", date, "monto", d.monto(), "medio", method, "ref", reference,
                "user", Actual.usuario().id());
        db.run("""
                INSERT INTO pago (id, cargo_id, fecha, monto, medio, referencia, registrado_por)
                VALUES (:id, :cargo, :fecha, :monto, :medio, :ref, :user)
                """, p);
        bitacora.registrar("CREAR", "pago", id, "Registró un pago de S/ " + d.monto() + " (" + method + ") de "
                + cargo.get("alumno") + " para «" + cargo.get("concepto") + "»", null, d);
        return id;
    }

    @Transactional
    public void anularPago(UUID id, String motivo) {
        String reason = AulaService.texto(motivo, 300, "Escribe el motivo de la anulación");
        var pay = db.require("SELECT cargo_id AS cargo, monto, fecha, medio, anulado_en AS anulado FROM pago WHERE id = :id",
                Db.p("id", id), "Pago no encontrado");
        var cargo = bloquear((UUID) pay.get("cargo"));
        int n = db.run("""
                UPDATE pago SET anulado_en = now(), anulado_por = :user, motivo_anulacion = :m
                 WHERE id = :id AND anulado_en IS NULL
                """, Db.p("id", id, "user", Actual.usuario().id(), "m", reason));
        if (n == 0) throw ApiException.conflict("El pago ya estaba anulado");
        bitacora.registrar("ANULAR", "pago", id, "Anuló un pago de S/ " + pay.get("monto") + " de " + cargo.get("alumno")
                + " («" + cargo.get("concepto") + "»). Motivo: " + reason, pay, null);
    }

    private Map<String, Object> bloquear(UUID id) {
        db.require("SELECT id FROM cargo WHERE id = :id FOR UPDATE", Db.p("id", id), "Cargo no encontrado");
        return foto(id);
    }

    private Map<String, Object> foto(UUID id) {
        return db.require("""
                SELECT c.concepto, c.vence, c.monto, c.pagado, c.anulado, s.apellidos || ', ' || s.nombres AS alumno
                  FROM v_cargo c JOIN alumno s ON s.id = c.alumno_id WHERE c.id = :id
                """, Db.p("id", id), "Cargo no encontrado");
    }

    private static void monto(BigDecimal value, boolean allowZero) {
        if (value == null || value.signum() < 0 || (!allowZero && value.signum() == 0) || value.compareTo(MAXIMO) > 0
                || value.stripTrailingZeros().scale() > 2)
            throw ApiException.bad("El monto no es válido");
    }
}
