package cl.gorearaucania.dti.modules.soporte.ticket;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;
import java.util.function.Supplier;
import javax.sql.DataSource;
import org.springframework.dao.DataAccessResourceFailureException;
import cl.gorearaucania.dti.common.persistence.JpaQueryExecutor;
import org.springframework.stereotype.Component;

/** PostgreSQL advisory-lock barrier shared by support writers and the destructive test reset. */
@Component
public final class SupportTicketMaintenanceCoordinator {
    // Reserved key pair "SUPP" / "REST"; advisory locks are database-wide and coordinate all app instances.
    private static final int LOCK_NAMESPACE = 1_398_098_000;
    private static final int LOCK_RESOURCE = 1_380_270_932;
    private final DataSource dataSource;
    private final ThreadLocal<Integer> sharedLockDepth = ThreadLocal.withInitial(() -> 0);

    public SupportTicketMaintenanceCoordinator(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    /**
     * Runs a writer only if it can acquire the shared database lock immediately.
     * This session advisory lock intentionally retains one JDBC connection through the callback.
     * A transaction-scoped JPA lock cannot replace it because the lock must span the complete callback.
     */
    public <T> Attempt<T> tryWithWriterLock(Supplier<T> operation) {
        int depth = sharedLockDepth.get();
        if (depth > 0) {
            sharedLockDepth.set(depth + 1);
            try {
                return new Attempt<>(true, operation.get());
            } finally {
                sharedLockDepth.set(depth);
            }
        }
        try (Connection connection = dataSource.getConnection()) {
            if (!tryLock(connection)) return new Attempt<>(false, null);
            sharedLockDepth.set(1);
            try {
                return new Attempt<>(true, operation.get());
            } finally {
                sharedLockDepth.remove();
                unlock(connection);
            }
        } catch (SQLException ex) {
            throw new DataAccessResourceFailureException("No se pudo coordinar la operación de Mesa de Soporte.", ex);
        }
    }

    /** Attempts the exclusive lock inside the reset transaction; rollback/commit release it automatically. */
    public boolean tryWithResetTransactionLock(JpaQueryExecutor jpa) {
        Boolean acquired = jpa.queryForObject("SELECT pg_try_advisory_xact_lock(?, ?)", Boolean.class,
                LOCK_NAMESPACE, LOCK_RESOURCE);
        return Boolean.TRUE.equals(acquired);
    }

    /** Transaction-scoped shared fence for mutations that enqueue label generations. */
    public boolean tryWithWriterTransactionLock(JpaQueryExecutor jpa) {
        Boolean acquired=jpa.queryForObject("SELECT pg_try_advisory_xact_lock_shared(?, ?)",Boolean.class,
                LOCK_NAMESPACE,LOCK_RESOURCE);
        return Boolean.TRUE.equals(acquired);
    }

    private static boolean tryLock(Connection connection) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("SELECT pg_try_advisory_lock_shared(?, ?)")) {
            statement.setInt(1, LOCK_NAMESPACE);
            statement.setInt(2, LOCK_RESOURCE);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() && result.getBoolean(1);
            }
        }
    }

    private static void unlock(Connection connection) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("SELECT pg_advisory_unlock_shared(?, ?)")) {
            statement.setInt(1, LOCK_NAMESPACE);
            statement.setInt(2, LOCK_RESOURCE);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next() || !result.getBoolean(1)) {
                    throw new SQLException("El lock compartido de Mesa de Soporte no estaba retenido.");
                }
            }
        } catch (SQLException unlockFailure) {
            // Never return a pooled connection with a session advisory lock still held.
            try {
                connection.abort(Runnable::run);
            } catch (SQLException abortFailure) {
                unlockFailure.addSuppressed(abortFailure);
            }
            throw unlockFailure;
        }
    }

    public record Attempt<T>(boolean acquired, T value) {
        public Optional<T> valueIfAcquired() {
            return acquired ? Optional.ofNullable(value) : Optional.empty();
        }
    }
}
