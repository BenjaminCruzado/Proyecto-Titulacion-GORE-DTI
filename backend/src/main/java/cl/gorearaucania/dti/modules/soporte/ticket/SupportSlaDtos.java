package cl.gorearaucania.dti.modules.soporte.ticket;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class SupportSlaDtos {
    private SupportSlaDtos() {}
    public record Configuration(int horasMaximasAsignacion, int porcentajeAlertaPreventiva,
            Map<String,Integer> horasMaximasResolucion, Instant fechaActualizacion) {}
    public record ConfigurationUpdate(@Min(1) @Max(720) int horasMaximasAsignacion,
            @Min(1) @Max(99) int porcentajeAlertaPreventiva,
            @Min(1) @Max(720) int horasResolucionBaja,
            @Min(1) @Max(720) int horasResolucionMedia,
            @Min(1) @Max(720) int horasResolucionAlta,
            @Min(1) @Max(720) int horasResolucionCritica) {}
    public record Audit(long id, int funcionarioId, String funcionario, Configuration anterior,
            Configuration nueva, Instant fechaRegistro) {}
    public record Alert(long ticketId, String codigoTicket, String asunto, String estado,
            String prioridad, String tipo, String titulo, Instant inicioReloj,
            double horasTranscurridas, int horasObjetivo, Integer porcentajeUmbral) {}
    public record AlertSummary(long ticketsConAlertas, List<Alert> alertas) {}
}
