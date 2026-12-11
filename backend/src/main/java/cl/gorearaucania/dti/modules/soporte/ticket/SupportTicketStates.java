package cl.gorearaucania.dti.modules.soporte.ticket;

public final class SupportTicketStates {
    private SupportTicketStates() {}
    public enum Message { PENDIENTE, PROCESANDO, PROCESADO, IGNORADO, FALLIDO, REVISION_MANUAL }
    public enum Conversation { PENDIENTE, ASOCIADA, REVISION_MANUAL, LEGACY_SUPPRESSED }
}
