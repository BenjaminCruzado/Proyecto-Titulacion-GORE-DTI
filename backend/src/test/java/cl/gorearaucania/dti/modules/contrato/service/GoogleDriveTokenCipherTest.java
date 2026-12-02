package cl.gorearaucania.dti.modules.contrato.service;

import static org.junit.jupiter.api.Assertions.*;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

class GoogleDriveTokenCipherTest {
    @Test void encryptsAndDecryptsWithAesGcm() {
        GoogleDriveTokenCipher cipher = new GoogleDriveTokenCipher();
        ReflectionTestUtils.setField(cipher, "encodedKey", Base64.getEncoder().encodeToString(new byte[32]));
        byte[] one = cipher.encrypt("refresh-token-secret");
        byte[] two = cipher.encrypt("refresh-token-secret");
        assertNotEquals(Base64.getEncoder().encodeToString(one), Base64.getEncoder().encodeToString(two));
        assertEquals("refresh-token-secret", cipher.decrypt(one));
        assertFalse(new String(one).contains("refresh-token-secret"));
    }

    @Test void refusesMissingOrInvalidEncryptionKey() {
        GoogleDriveTokenCipher cipher = new GoogleDriveTokenCipher();
        ReflectionTestUtils.setField(cipher, "encodedKey", "");
        ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> cipher.encrypt("token"));
        assertEquals(503, error.getStatusCode().value());
    }

    @Test void rejectsCiphertextTampering() {
        GoogleDriveTokenCipher cipher = new GoogleDriveTokenCipher();
        ReflectionTestUtils.setField(cipher, "encodedKey", Base64.getEncoder().encodeToString(new byte[32]));
        byte[] encrypted = cipher.encrypt("refresh-token-secret");
        encrypted[encrypted.length - 1] ^= 1;
        assertThrows(ResponseStatusException.class, () -> cipher.decrypt(encrypted));
    }
}
