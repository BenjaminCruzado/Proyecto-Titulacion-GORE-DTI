package cl.gorearaucania.dti.modules.contrato.service;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class GoogleDriveTokenCipher {
    private static final int IV_LENGTH = 12;
    private static final String VERSION = "v1";
    private final SecureRandom random = new SecureRandom();
    @Value("${google.drive.token-encryption-key:}") private String encodedKey;

    public byte[] encrypt(String token) {
        try {
            byte[] iv = new byte[IV_LENGTH]; random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key(), "AES"), new GCMParameterSpec(128, iv));
            return ByteBuffer.allocate(iv.length + 1 + cipher.getOutputSize(token.getBytes(StandardCharsets.UTF_8).length))
                    .put(iv).put((byte) 1).put(cipher.doFinal(token.getBytes(StandardCharsets.UTF_8))).array();
        } catch (ResponseStatusException e) { throw e; }
        catch (Exception e) { throw unavailable(); }
    }

    public String decrypt(byte[] value) {
        try {
            ByteBuffer input = ByteBuffer.wrap(value);
            byte[] iv = new byte[IV_LENGTH]; input.get(iv);
            if (input.get() != 1) throw new IllegalArgumentException();
            byte[] encrypted = new byte[input.remaining()]; input.get(encrypted);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key(), "AES"), new GCMParameterSpec(128, iv));
            return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
        } catch (ResponseStatusException e) { throw e; }
        catch (Exception e) { throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "No se pudo utilizar de forma segura la conexión Google Drive. Contacta a soporte."); }
    }

    public String version() { return VERSION; }
    private byte[] key() {
        try {
            byte[] key = Base64.getDecoder().decode(encodedKey == null ? "" : encodedKey);
            if (key.length != 32) throw new IllegalArgumentException();
            return key;
        } catch (Exception e) { throw unavailable(); }
    }
    private static ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "Google Drive no está configurado para proteger credenciales. Contacta a soporte.");
    }
}
