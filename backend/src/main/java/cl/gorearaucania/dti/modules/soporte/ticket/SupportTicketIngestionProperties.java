package cl.gorearaucania.dti.modules.soporte.ticket;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("google.support-gmail.ingestion")
public record SupportTicketIngestionProperties(boolean enabled, int fixedDelayMillis, int pageSize,
        int historyPageSize, int batchSize, int leaseSeconds, int retryDelaySeconds) {
    public SupportTicketIngestionProperties {
        if(fixedDelayMillis<1000) fixedDelayMillis=30000;
        if(pageSize<1) pageSize=10;else if(pageSize>100) pageSize=100;
        if(historyPageSize<1||historyPageSize>500) historyPageSize=250;
        if(batchSize<1||batchSize>100) batchSize=20;
        if(leaseSeconds<60) leaseSeconds=600;
        if(retryDelaySeconds<15) retryDelaySeconds=60;
    }
}
