package cl.gorearaucania.dti.modules.soporte.gmail;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import cl.gorearaucania.dti.modules.soporte.ticket.SupportTicketIngestionProperties;

@Configuration
@EnableConfigurationProperties({SupportGmailProperties.class,SupportTicketIngestionProperties.class})
public class SupportGmailConfiguration {}
