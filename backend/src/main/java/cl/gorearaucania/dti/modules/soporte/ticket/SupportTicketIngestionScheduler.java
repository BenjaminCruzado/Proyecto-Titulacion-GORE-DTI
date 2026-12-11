package cl.gorearaucania.dti.modules.soporte.ticket;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix="google.support-gmail.ingestion",name="enabled",havingValue="true")
public class SupportTicketIngestionScheduler {
    private static final Logger LOG=LoggerFactory.getLogger(SupportTicketIngestionScheduler.class);
    private final SupportTicketIngestionService ingestion;
    private final SupportTicketProcessor processor;
    public SupportTicketIngestionScheduler(SupportTicketIngestionService ingestion,SupportTicketProcessor processor){this.ingestion=ingestion;this.processor=processor;}
    @Scheduled(fixedDelayString="${google.support-gmail.ingestion.fixed-delay-millis:30000}")
    public void poll() {
        try { int captured=ingestion.pollOnce();int processed=processor.processBatch();if(captured>0||processed>0)LOG.info("Ingesta de soporte: {} mensajes capturados, {} procesados.",captured,processed); }
        catch(Exception ex){LOG.warn("Falló el ciclo de ingesta de soporte ({}).",ex.getClass().getSimpleName());}
    }
}
