package cl.gorearaucania.dti.modules.soporte.gmail;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("google.support-gmail")
public record SupportGmailProperties(boolean enabled, String clientId, String clientSecret,
        String redirectUri, String mailbox, String encryptionKey) {}
