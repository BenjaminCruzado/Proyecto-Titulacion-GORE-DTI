package cl.gorearaucania.dti.modules.solicitud.repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Tuple;
import jakarta.persistence.TupleElement;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/** Runs Module 1 PostgreSQL projections and mutations through JPA's EntityManager. */
@Component
public class SolicitudJpaQuery {
    private final EntityManager entityManager;

    public SolicitudJpaQuery(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    public <T> List<T> query(String sql, RowMapper<T> mapper, Object... parameters) {
        jakarta.persistence.Query query = entityManager.createNativeQuery(numberParameters(sql), Tuple.class);
        bind(query, parameters);
        @SuppressWarnings("unchecked") List<Tuple> rows = query.getResultList();
        List<T> result = new ArrayList<>(rows.size());
        for (int i = 0; i < rows.size(); i++) result.add(mapper.mapRow(new JpaRow(rows.get(i)), i));
        return result;
    }

    public <T> T queryForObject(String sql, Class<T> type, Object... parameters) {
        List<Tuple> rows = rawQuery(sql, parameters);
        if (rows.isEmpty()) return null;
        Object value = rows.getFirst().get(0);
        if (value == null) return null;
        if (type.isInstance(value)) return type.cast(value);
        if (Number.class.isAssignableFrom(type) && value instanceof Number number) {
            if (type == Long.class) return type.cast(number.longValue());
            if (type == Integer.class) return type.cast(number.intValue());
            if (type == Short.class) return type.cast(number.shortValue());
        }
        return type.cast(value);
    }

    public <T> T queryForObject(String sql, RowMapper<T> mapper, Object... parameters) {
        List<T> rows = query(sql, mapper, parameters);
        if (rows.isEmpty()) return null;
        if (rows.size() > 1) throw new IllegalStateException("La consulta esperaba una fila y devolvió varias.");
        return rows.getFirst();
    }

    public int update(String sql, Object... parameters) {
        var query = entityManager.createNativeQuery(numberParameters(sql));
        bind(query, parameters);
        return query.executeUpdate();
    }

    private List<Tuple> rawQuery(String sql, Object... parameters) {
        jakarta.persistence.Query query = entityManager.createNativeQuery(numberParameters(sql), Tuple.class);
        bind(query, parameters);
        @SuppressWarnings("unchecked") List<Tuple> rows = query.getResultList();
        return rows;
    }

    private static void bind(jakarta.persistence.Query query, Object[] parameters) {
        for (int i = 0; i < parameters.length; i++) query.setParameter(i + 1, parameters[i]);
    }

    private static String numberParameters(String sql) {
        StringBuilder result = new StringBuilder(sql.length() + 16);
        boolean single = false, quotedIdentifier = false, dollar = false;
        int parameter = 0;
        for (int i = 0; i < sql.length(); i++) {
            char c = sql.charAt(i);
            if (c == '\'' && !quotedIdentifier && !dollar) {
                if (single && i + 1 < sql.length() && sql.charAt(i + 1) == '\'') {
                    result.append("''"); i++; continue;
                }
                single = !single;
            } else if (c == '"' && !single && !dollar) quotedIdentifier = !quotedIdentifier;
            else if (c == '$' && !single && !quotedIdentifier) dollar = !dollar;
            if (c == '?' && !single && !quotedIdentifier && !dollar) {
                result.append('?').append(++parameter);
                if (i + 1 < sql.length() && sql.charAt(i + 1) == ':') result.append(' ');
            } else result.append(c);
        }
        return result.toString();
    }

    @FunctionalInterface
    public interface RowMapper<T> { T mapRow(JpaRow row, int rowNumber); }

    public static final class JpaRow {
        private final Tuple tuple;
        private JpaRow(Tuple tuple) { this.tuple = tuple; }
        public String getString(String alias) { Object value = get(alias); return value == null ? null : value.toString(); }
        public String getString(int index) { Object value = get(index); return value == null ? null : value.toString(); }
        public int getInt(String alias) { return ((Number) get(alias)).intValue(); }
        public int getInt(int index) { return ((Number) get(index)).intValue(); }
        public long getLong(String alias) { return ((Number) get(alias)).longValue(); }
        public long getLong(int index) { return ((Number) get(index)).longValue(); }
        public boolean getBoolean(String alias) { return Boolean.TRUE.equals(get(alias)); }
        public boolean getBoolean(int index) { return Boolean.TRUE.equals(get(index)); }
        public <T> T getObject(String alias, Class<T> type) {
            Object value = get(alias);
            if (value == null) return null;
            if (type.isInstance(value)) return type.cast(value);
            if (type == java.time.OffsetDateTime.class && value instanceof java.time.Instant instant) {
                return type.cast(instant.atOffset(java.time.ZoneOffset.UTC));
            }
            if (Number.class.isAssignableFrom(type) && value instanceof Number number) {
                if (type == Integer.class) return type.cast(number.intValue());
                if (type == Long.class) return type.cast(number.longValue());
            }
            return type.cast(value);
        }
        public <T> T getObject(int index, Class<T> type) {
            Object value = get(index);
            if (value == null) return null;
            if (type.isInstance(value)) return type.cast(value);
            if (type == java.time.OffsetDateTime.class && value instanceof java.time.Instant instant) {
                return type.cast(instant.atOffset(java.time.ZoneOffset.UTC));
            }
            if (Number.class.isAssignableFrom(type) && value instanceof Number number) {
                if (type == Integer.class) return type.cast(number.intValue());
                if (type == Long.class) return type.cast(number.longValue());
            }
            return type.cast(value);
        }
        public Object getObject(String alias) { return get(alias); }
        public Object getObject(int index) { return get(index); }
        private Object get(String alias) { return tuple.get(alias); }
        private Object get(int index) { return tuple.get(index - 1); }
    }
}
