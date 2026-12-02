package cl.gorearaucania.dti.modules.contrato.service;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class GoogleDriveEmailPolicyTest {
    @Test void acceptsOnlyExactInstitutionalDomain() {
        assertTrue(GoogleDriveService.isInstitutionalEmail("funcionario@gorearaucania.cl"));
        assertTrue(GoogleDriveService.isInstitutionalEmail("funcionario@GOREARAUCANIA.CL"));
        assertFalse(GoogleDriveService.isInstitutionalEmail("funcionario@sub.gorearaucania.cl"));
        assertFalse(GoogleDriveService.isInstitutionalEmail("funcionario@gorearaucania.cl.evil.test"));
        assertFalse(GoogleDriveService.isInstitutionalEmail("gorearaucania.cl"));
        assertFalse(GoogleDriveService.isInstitutionalEmail(null));
    }
}
