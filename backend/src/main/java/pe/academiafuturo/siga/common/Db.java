package pe.academiafuturo.siga.common;

import java.sql.Time;
import java.sql.Timestamp;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import org.springframework.jdbc.core.ColumnMapRowMapper;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Acceso mínimo a PostgreSQL: filas como mapas con tipos java.time. */
@Component
public class Db {
    private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm");
    private final JdbcClient jdbc;
    private final Reloj reloj;

    public Db(JdbcClient jdbc, Reloj reloj) {
        this.jdbc = jdbc;
        this.reloj = reloj;
    }

    /** Parámetros con nombre; admite valores nulos. */
    public static Map<String, Object> p(Object... pairs) {
        Map<String, Object> map = new HashMap<>();
        for (int i = 0; i < pairs.length; i += 2) map.put((String) pairs[i], pairs[i + 1]);
        return map;
    }

    /** Una lista vacía no es válida dentro de IN (...). */
    public static List<UUID> ids(Collection<UUID> values) {
        return values == null || values.isEmpty() ? List.of(new UUID(0, 0)) : List.copyOf(values);
    }

    public List<Map<String, Object>> list(String sql, Map<String, Object> params) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Map<String, Object> raw : jdbc.sql(sql).params(params).query().listOfRows()) {
            Map<String, Object> row = new LinkedHashMap<>();
            raw.forEach((key, value) -> row.put(key, convert(value, reloj.zona())));
            rows.add(row);
        }
        return rows;
    }

    public List<Map<String, Object>> list(String sql) {
        return list(sql, Map.of());
    }

    /**
     * Entrega las filas de a una, sin juntar la tabla entera en memoria. Necesita una transacción abierta:
     * sin ella el controlador de PostgreSQL trae todo de golpe.
     */
    public void cada(String sql, Map<String, Object> params, Consumer<Map<String, Object>> fila) {
        ColumnMapRowMapper mapper = new ColumnMapRowMapper();
        RowCallbackHandler handler = rs -> {
            Map<String, Object> row = new LinkedHashMap<>();
            mapper.mapRow(rs, 0).forEach((key, value) -> row.put(key, convert(value, reloj.zona())));
            fila.accept(row);
        };
        jdbc.sql(sql).withFetchSize(1000).params(params).query(handler);
    }

    public Optional<Map<String, Object>> one(String sql, Map<String, Object> params) {
        return list(sql, params).stream().findFirst();
    }

    public Map<String, Object> require(String sql, Map<String, Object> params, String missing) {
        return one(sql, params).orElseThrow(() -> ApiException.notFound(missing));
    }

    public long count(String sql, Map<String, Object> params) {
        return jdbc.sql(sql).params(params).query(Long.class).single();
    }

    public int run(String sql, Map<String, Object> params) {
        return jdbc.sql(sql).params(params).update();
    }

    private static Object convert(Object value, ZoneId zone) {
        if (value instanceof java.sql.Date d) return d.toLocalDate();
        if (value instanceof Time t) return t.toLocalTime().format(HM);
        if (value instanceof Timestamp ts) return ts.toInstant().atZone(zone).toOffsetDateTime();
        return value;
    }
}
