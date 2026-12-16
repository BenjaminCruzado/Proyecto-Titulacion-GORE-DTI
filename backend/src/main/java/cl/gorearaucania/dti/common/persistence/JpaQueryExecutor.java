package cl.gorearaucania.dti.common.persistence;

import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import org.hibernate.query.NativeQuery;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.dao.IncorrectResultSizeDataAccessException;
import org.springframework.stereotype.Component;
import org.springframework.context.annotation.Primary;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Executes PostgreSQL-specific statements through JPA's EntityManager. */
@Component
@Primary
public class JpaQueryExecutor {
    @FunctionalInterface
    public interface RowMapper<T> {
        T mapRow(NativeRow row, int rowNumber);
    }

    @FunctionalInterface
    public interface ResultExtractor<T> {
        T extractData(NativeCursor rows);
    }

    private final EntityManager entityManager;
    private final TransactionTemplate transactions;

    public JpaQueryExecutor(EntityManager entityManager, PlatformTransactionManager transactionManager) {
        this.entityManager = entityManager;
        this.transactions = new TransactionTemplate(transactionManager);
    }

    public int update(String sql, Object... parameters) {
        Function<Void, Integer> execute = ignored -> bind(entityManager.createNativeQuery(jpaParameters(sql)), parameters).executeUpdate();
        if (TransactionSynchronizationManager.isActualTransactionActive()) return execute.apply(null);
        return transactions.execute(status -> execute.apply(null));
    }

    public <T> List<T> query(String sql, RowMapper<T> mapper, Object... parameters) {
        NativeQuery<NativeRow> query = entityManager.createNativeQuery(jpaParameters(sql))
                .unwrap(NativeQuery.class)
                .setTupleTransformer((tuple, aliases) -> new NativeRow(tuple, aliases));
        bind(query, parameters);
        List<NativeRow> rows = query.getResultList();
        List<T> mapped = new ArrayList<>(rows.size());
        for (int index = 0; index < rows.size(); index++) mapped.add(mapper.mapRow(rows.get(index), index));
        return mapped;
    }

    public <T> T query(String sql, ResultExtractor<T> extractor, Object... parameters) {
        List<NativeRow> rows = rawRows(sql, parameters);
        return extractor.extractData(new NativeCursor(rows));
    }

    public void query(String sql, RowCallbackHandler callback, Object... parameters) {
        List<NativeRow> rows = rawRows(sql, parameters);
        for (NativeRow row : rows) callback.processRow(row);
    }

    @FunctionalInterface
    public interface RowCallbackHandler {
        void processRow(NativeRow row);
    }

    public <T> T queryForObject(String sql, Class<T> resultType, Object... parameters) {
        List<?> rows = bind(entityManager.createNativeQuery(jpaParameters(sql)), parameters).getResultList();
        if (rows.isEmpty()) throw new EmptyResultDataAccessException(1);
        if (rows.size() != 1) throw new IncorrectResultSizeDataAccessException(1, rows.size());
        Object value = rows.getFirst();
        if (value instanceof Object[] tuple) {
            if (tuple.length != 1) throw new IncorrectResultSizeDataAccessException(1, tuple.length);
            value = tuple[0];
        }
        return convert(value, resultType);
    }

    public <T> T queryForObject(String sql, RowMapper<T> mapper, Object... parameters) {
        List<T> rows = query(sql, mapper, parameters);
        if (rows.isEmpty()) throw new EmptyResultDataAccessException(1);
        if (rows.size() != 1) throw new IncorrectResultSizeDataAccessException(1, rows.size());
        return rows.getFirst();
    }

    public int[] batchUpdate(String sql, List<Object[]> batches) {
        int[] results = new int[batches.size()];
        for (int index = 0; index < batches.size(); index++) results[index] = update(sql, batches.get(index));
        return results;
    }

    private List<NativeRow> rawRows(String sql, Object[] parameters) {
        NativeQuery<NativeRow> query = entityManager.createNativeQuery(jpaParameters(sql))
                .unwrap(NativeQuery.class)
                .setTupleTransformer((tuple, aliases) -> new NativeRow(tuple, aliases));
        return bind(query, parameters).getResultList();
    }

    private static <Q extends jakarta.persistence.Query> Q bind(Q query, Object[] parameters) {
        for (int index = 0; index < parameters.length; index++) query.setParameter(index + 1, parameters[index]);
        return query;
    }

    private static String jpaParameters(String sql) {
        StringBuilder output = new StringBuilder(sql.length() + 16);
        int parameter = 0;
        char quote = 0;
        for (int index = 0; index < sql.length(); index++) {
            char current = sql.charAt(index);
            if (quote != 0) {
                output.append(current);
                if (current == quote) {
                    if (index + 1 < sql.length() && sql.charAt(index + 1) == quote) output.append(sql.charAt(++index));
                    else quote = 0;
                } else if (current == '\\' && quote == '\'' && index + 1 < sql.length()) {
                    output.append(sql.charAt(++index));
                }
                continue;
            }
            if (current == '\'' || current == '"') {
                quote = current;
                output.append(current);
                continue;
            }
            if (current == '-' && index + 1 < sql.length() && sql.charAt(index + 1) == '-') {
                int end = sql.indexOf('\n', index);
                if (end < 0) end = sql.length() - 1;
                output.append(sql, index, end + 1);
                index = end;
                continue;
            }
            if (current == '/' && index + 1 < sql.length() && sql.charAt(index + 1) == '*') {
                int end = sql.indexOf("*/", index + 2);
                if (end < 0) end = sql.length() - 2;
                output.append(sql, index, end + 2);
                index = end + 1;
                continue;
            }
            if (current == '?' && isParameter(sql, index)) {
                int castStart = index + 1;
                while (castStart < sql.length() && Character.isWhitespace(sql.charAt(castStart))) castStart++;
                if (castStart + 2 < sql.length() && sql.startsWith("::", castStart)
                        && (Character.isLetter(sql.charAt(castStart + 2)) || sql.charAt(castStart + 2) == '_')) {
                    int typeEnd = castStart + 3;
                    while (typeEnd < sql.length()) {
                        char typeChar = sql.charAt(typeEnd);
                        if (Character.isLetterOrDigit(typeChar) || typeChar == '_' || typeChar == '.' || typeChar == '[' || typeChar == ']') typeEnd++;
                        else break;
                    }
                    output.append("CAST(?").append(++parameter).append(" AS ")
                            .append(sql, castStart + 2, typeEnd).append(')');
                    index = typeEnd - 1;
                } else {
                    output.append('?').append(++parameter);
                }
            } else output.append(current);
        }
        return output.toString();
    }

    private static boolean isParameter(String sql, int index) {
        if (index + 1 < sql.length() && (sql.charAt(index + 1) == '|' || sql.charAt(index + 1) == '&'
                || Character.isDigit(sql.charAt(index + 1)))) return false;
        int next = index + 1;
        while (next < sql.length() && Character.isWhitespace(sql.charAt(next))) next++;
        int previous = index - 1;
        while (previous >= 0 && Character.isWhitespace(sql.charAt(previous))) previous--;
        if (next < sql.length() && sql.charAt(next) == '\'' && previous >= 0
                && (Character.isLetterOrDigit(sql.charAt(previous)) || sql.charAt(previous) == '_' || sql.charAt(previous) == ')')) {
            return false;
        }
        return true;
    }

    @SuppressWarnings("unchecked")
    private static <T> T convert(Object value, Class<T> target) {
        if (value == null) return null;
        if (target.isInstance(value)) return (T) value;
        if (target == String.class) return (T) value.toString();
        if (value instanceof Number number) {
            if (target == Integer.class || target == int.class) return (T) Integer.valueOf(number.intValue());
            if (target == Long.class || target == long.class) return (T) Long.valueOf(number.longValue());
            if (target == Double.class || target == double.class) return (T) Double.valueOf(number.doubleValue());
            if (target == BigDecimal.class) return (T) (value instanceof BigDecimal ? value : BigDecimal.valueOf(number.doubleValue()));
        }
        if (target == Boolean.class || target == boolean.class) {
            if (value instanceof Number number) return (T) Boolean.valueOf(number.intValue() != 0);
            return (T) Boolean.valueOf(value.toString());
        }
        if (target == UUID.class) return (T) UUID.fromString(value.toString());
        if (target == Instant.class) return (T) instant(value);
        if (target == OffsetDateTime.class) return (T) (value instanceof Instant instant ? instant.atOffset(ZoneOffset.UTC) : value);
        if (target == LocalDate.class && value instanceof LocalDate date) return (T) date;
        throw new IllegalArgumentException("Cannot convert native-query result from " + value.getClass().getName() + " to " + target.getName());
    }

    private static Instant instant(Object value) {
        if (value instanceof Instant instant) return instant;
        if (value instanceof OffsetDateTime dateTime) return dateTime.toInstant();
        if (value instanceof LocalDateTime dateTime) return dateTime.toInstant(ZoneOffset.UTC);
        return Instant.parse(value.toString());
    }

    public static class NativeRow {
        private final Object[] values;
        private final String[] aliases;
        private boolean wasNull;

        NativeRow(Object[] values, String[] aliases) {
            this.values = values;
            this.aliases = aliases == null ? new String[0] : aliases;
        }

        public String getString(int column) { Object value = value(column); return value == null ? null : value.toString(); }
        public String getString(String column) { Object value = value(column); return value == null ? null : value.toString(); }
        public int getInt(int column) { Number value = (Number) value(column); return value == null ? 0 : value.intValue(); }
        public int getInt(String column) { Number value = (Number) value(column); return value == null ? 0 : value.intValue(); }
        public long getLong(int column) { Number value = (Number) value(column); return value == null ? 0L : value.longValue(); }
        public long getLong(String column) { Number value = (Number) value(column); return value == null ? 0L : value.longValue(); }
        public double getDouble(String column) { Number value = (Number) value(column); return value == null ? 0d : value.doubleValue(); }
        public boolean getBoolean(int column) { Object value = value(column); return value != null && (value instanceof Boolean b ? b : Boolean.parseBoolean(value.toString())); }
        public boolean getBoolean(String column) { Object value = value(column); return value != null && (value instanceof Boolean b ? b : Boolean.parseBoolean(value.toString())); }
        public byte[] getBytes(int column) { return (byte[]) value(column); }
        public byte[] getBytes(String column) { return (byte[]) value(column); }
        public BigDecimal getBigDecimal(int column) { return (BigDecimal) value(column); }
        public BigDecimal getBigDecimal(String column) { return (BigDecimal) value(column); }
        public Object getObject(int column) { return value(column); }
        public Object getObject(String column) { return value(column); }
        public <T> T getObject(int column, Class<T> target) { return convert(value(column), target); }
        public <T> T getObject(String column, Class<T> target) { return convert(value(column), target); }
        public Instant getInstant(int column) { Object value = value(column); return value == null ? null : instant(value); }
        public Instant getInstant(String column) { Object value = value(column); return value == null ? null : instant(value); }
        public LocalDate getLocalDate(int column) { return convert(value(column), LocalDate.class); }
        public LocalDate getLocalDate(String column) { return convert(value(column), LocalDate.class); }
        public boolean wasNull() { return wasNull; }

        Object value(int column) {
            if (column < 1 || column > values.length) throw new IndexOutOfBoundsException("Native query column " + column);
            Object value = values[column - 1];
            wasNull = value == null;
            return value;
        }

        Object value(String column) {
            for (int index = 0; index < aliases.length; index++) {
                if (column.equalsIgnoreCase(aliases[index])) return value(index + 1);
            }
            throw new IllegalArgumentException("Native query did not return column alias '" + column + "'. Available aliases " + List.of(aliases));
        }
    }

    public static final class NativeCursor {
        private final List<NativeRow> rows;
        private int current = -1;

        NativeCursor(List<NativeRow> rows) { this.rows = rows; }
        public static NativeCursor empty() { return new NativeCursor(List.of()); }
        public static NativeCursor single(Object... values) {
            return new NativeCursor(List.of(new NativeRow(values, new String[0])));
        }
        public boolean next() { if (current + 1 >= rows.size()) return false; current++; return true; }
        private NativeRow row() { if (current < 0 || current >= rows.size()) throw new IllegalStateException("Call next() before reading a row."); return rows.get(current); }
        public String getString(int column) { return row().getString(column); }
        public String getString(String column) { return row().getString(column); }
        public int getInt(int column) { return row().getInt(column); }
        public int getInt(String column) { return row().getInt(column); }
        public long getLong(int column) { return row().getLong(column); }
        public long getLong(String column) { return row().getLong(column); }
        public double getDouble(String column) { return row().getDouble(column); }
        public boolean getBoolean(int column) { return row().getBoolean(column); }
        public Object getObject(int column) { return row().getObject(column); }
        public Object getObject(String column) { return row().getObject(column); }
        public <T> T getObject(int column, Class<T> target) { return row().getObject(column, target); }
        public <T> T getObject(String column, Class<T> target) { return row().getObject(column, target); }
        public byte[] getBytes(int column) { return row().getBytes(column); }
        public byte[] getBytes(String column) { return row().getBytes(column); }
        public BigDecimal getBigDecimal(int column) { return row().getBigDecimal(column); }
        public LocalDate getLocalDate(int column) { return row().getLocalDate(column); }
        public Instant getInstant(int column) { return row().getInstant(column); }
        public Instant getInstant(String column) { return row().getInstant(column); }
        public boolean wasNull() { return row().wasNull(); }
    }
}
