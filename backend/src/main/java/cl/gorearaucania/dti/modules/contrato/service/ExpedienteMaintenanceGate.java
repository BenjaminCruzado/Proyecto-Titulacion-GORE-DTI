package cl.gorearaucania.dti.modules.contrato.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** Coordinates short-lived RF-CON-01 writes with the exclusive test-data reset operation. */
@Component
public final class ExpedienteMaintenanceGate {
    private int activeWriters;
    private boolean resetting;

    public synchronized Permit enterWrite() {
        if (resetting) throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Los expedientes están en mantenimiento. Intenta nuevamente en unos segundos.");
        activeWriters++;
        return new Permit(this);
    }

    public synchronized ResetPermit beginReset() {
        if (resetting || activeWriters > 0) throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Hay una operación de expedientes iniciándose. Espera a que termine e inténtalo nuevamente.");
        resetting = true;
        return new ResetPermit(this);
    }

    private synchronized void leaveWrite() { activeWriters = Math.max(0, activeWriters - 1); }
    private synchronized void endReset() { resetting = false; }

    public static final class Permit implements AutoCloseable {
        private final ExpedienteMaintenanceGate owner;
        private boolean closed;
        private Permit(ExpedienteMaintenanceGate owner) { this.owner = owner; }
        @Override public void close() { synchronized (this) { if (closed) return; closed = true; } owner.leaveWrite(); }
    }

    public static final class ResetPermit implements AutoCloseable {
        private final ExpedienteMaintenanceGate owner;
        private boolean closed;
        private ResetPermit(ExpedienteMaintenanceGate owner) { this.owner = owner; }
        @Override public void close() { synchronized (this) { if (closed) return; closed = true; } owner.endReset(); }
    }
}
