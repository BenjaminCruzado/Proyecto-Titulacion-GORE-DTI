package cl.gorearaucania.dti.modules.soporte.gmail;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class SupportGmailTokenCipher {
    private static final int IV_SIZE = 12;
    private final SecureRandom random = new SecureRandom();
    private final SupportGmailProperties properties;

    public SupportGmailTokenCipher(SupportGmailProperties properties) { this.properties = properties; }

    public byte[] encrypt(String token) {
        try {
            byte[] iv = new byte[IV_SIZE]; random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key(), "AES"), new GCMParameterSpec(128, iv));
            byte[] encrypted = cipher.doFinal(token.getBytes(StandardCharsets.UTF_8));
            return ByteBuffer.allocate(1 + iv.length + encrypted.length).put((byte) 1).put(iv).put(encrypted).array();
        } catch (Exception e) { throw unavailable(); }
    }

    public String decrypt(byte[] value) {
        try {
            ByteBuffer input = ByteBuffer.wrap(value);
            if (input.get() != 1) throw new IllegalArgumentException("Unsupported token format");
            byte[] iv = new byte[IV_SIZE]; input.get(iv);
            byte[] encrypted = new byte[input.remaining()]; input.get(encrypted);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key(), "AES"), new GCMParameterSpec(128, iv));
            return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
        } catch (Exception e) { throw unavailable(); }
    }

    private byte[] key() {
        try {
            byte[] key = Base64.getDecoder().decode(properties.encryptionKey() == null ? "" : properties.encryptionKey());
            if (key.length != 32) throw new IllegalArgumentException("AES-256 key required");
            return key;
        } catch (Exception e) { throw unavailable(); }
    }

    private static ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "La protección de credenciales Gmail de Soporte no está configurada correctamente.");
    }
}
