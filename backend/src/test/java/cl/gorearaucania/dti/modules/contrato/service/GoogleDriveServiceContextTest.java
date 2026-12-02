package cl.gorearaucania.dti.modules.contrato.service;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;

import cl.gorearaucania.dti.modules.contrato.repository.GoogleDriveCredentialRepository;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;

class GoogleDriveServiceContextTest {
    @Test void createsDriveServiceWithoutRestClientBuilderBean() {
        try (var context = new AnnotationConfigApplicationContext()) {
            context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("drive-test", Map.of(
                    "google.drive.redirect-uri", "http://localhost:4200/api/integraciones/google-drive/callback",
                    "google.drive.root-folder-id", "configured-root")));
            context.registerBean(GoogleDriveCredentialRepository.class, () -> mock(GoogleDriveCredentialRepository.class));
            context.registerBean(GoogleDriveTokenCipher.class, () -> mock(GoogleDriveTokenCipher.class));
            context.registerBean(GoogleDriveDocumentProcessingService.class,
                    () -> new GoogleDriveDocumentProcessingService(new GoogleDriveDocumentTextExtractor()));
            context.registerBean(GoogleDriveService.class);
            context.refresh();

            assertNotNull(context.getBean(GoogleDriveService.class));
        }
    }
}
