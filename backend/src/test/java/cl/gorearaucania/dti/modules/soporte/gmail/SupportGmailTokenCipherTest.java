package cl.gorearaucania.dti.modules.soporte.gmail;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class SupportGmailTokenCipherTest {
    @Test void encryptsAndDecryptsWithAuthenticatedEncryption() {
        SupportGmailTokenCipher cipher = new SupportGmailTokenCipher(properties(Base64.getEncoder().encodeToString(new byte[32])));
        byte[] first = cipher.encrypt("refresh-token-test");
        byte[] second = cipher.encrypt("refresh-token-test");
        assertEquals("refresh-token-test", cipher.decrypt(first));
        assertNotEquals(java.util.Arrays.toString(first), java.util.Arrays.toString(second));
        first[first.length - 1] ^= 1;
        assertThrows(ResponseStatusException.class, () -> cipher.decrypt(first));
    }

    @Test void rejectsMissingOrInvalidKey() {
        SupportGmailTokenCipher cipher = new SupportGmailTokenCipher(properties(""));
        assertThrows(ResponseStatusException.class, () -> cipher.encrypt("refresh-token-test"));
    }

    private static SupportGmailProperties properties(String key) {
        return new SupportGmailProperties(true, "client", "secret", "http://localhost/callback", "user@gorearaucania.cl", key);
    }
}
