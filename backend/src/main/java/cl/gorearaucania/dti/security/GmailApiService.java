package cl.gorearaucania.dti.security;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Service
public class GmailApiService {
    private static final Logger LOG = LoggerFactory.getLogger(GmailApiService.class);
    private static final String SCOPE = "https://www.googleapis.com/auth/gmail.send";
    private final AuthRepository repository;
    private final RestClient client = RestClient.create();
    private final SecureRandom random = new SecureRandom();
    private final AtomicReference<AccessToken> cachedAccess = new AtomicReference<>();
    private final java.util.concurrent.ConcurrentHashMap<String, Long> states = new java.util.concurrent.ConcurrentHashMap<>();
    @Value("${auth.google.client-id:}") private String clientId;
    @Value("${auth.google.client-secret:}") private String clientSecret;
    @Value("${auth.google.redirect-uri}") private String redirectUri;
    @Value("${auth.google.sender:}") private String sender;
    @Value("${auth.google.encryption-key:}") private String encryptionKey;
    @Value("${auth.google.setup-key:}") private String setupKey;

    public GmailApiService(AuthRepository repository) { this.repository = repository; }

    public String authorizationUrl(String suppliedKey) {
        requireSetupKey(suppliedKey);
        requireOAuthConfig();
        byte[] bytes = new byte[32]; random.nextBytes(bytes);
        String state = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        states.put(state, System.currentTimeMillis() + 300_000L);
        return "https://accounts.google.com/o/oauth2/v2/auth?client_id=" + enc(clientId)
                + "&redirect_uri=" + enc(redirectUri) + "&response_type=code&access_type=offline&prompt=consent"
                + "&scope=" + enc(SCOPE) + "&state=" + enc(state);
    }

    @Transactional
    public void acceptAuthorization(String code, String state) {
        consumeState(state);
        requireOAuthConfig();
        Map<?, ?> token = client.post().uri("https://oauth2.googleapis.com/token")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form(Map.of(
                        "code", code, "client_id", clientId, "client_secret", clientSecret,
                        "redirect_uri", redirectUri, "grant_type", "authorization_code")))
                .retrieve().body(Map.class);
        String refresh = token == null ? null : (String) token.get("refresh_token");
        if (refresh == null || refresh.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Google no entregó un refresh token. Revoca el acceso OAuth y autoriza nuevamente.");
        repository.saveGoogleRefreshToken(encrypt(refresh));
        cachedAccess.set(null);
    }

    /** Consumes the one-time OAuth state when Google returns a denial/error; it never changes stored credentials. */
    public void discardFailedAuthorization(String state) { consumeState(state); }

    private void consumeState(String state) {
        Long expiry = state == null ? null : states.remove(state);
        if (expiry == null || expiry < System.currentTimeMillis()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Autorización OAuth inválida o vencida.");
        }
    }

    public void sendVerificationCode(String email, String code, int minutes) {
        if (sender == null || sender.isBlank()) throw new IllegalStateException("Falta configurar GOOGLE_GMAIL_SENDER.");
        String subject = "Codigo para crear tu contraseña - GORE DTI";
        String body = "Hola,\n\nTu código para crear la contraseña de acceso al sistema GORE DTI es:\n\n"
                + code + "\n\nEl código vence en " + minutes + " minutos y solo puede utilizarse una vez.\n"
                + "Si no solicitaste este código, puedes ignorar este mensaje.\n\nGORE DTI";
        String encodedSubject = "=?UTF-8?B?" + Base64.getEncoder().encodeToString(subject.getBytes(StandardCharsets.UTF_8)) + "?=";
        String encodedBody = Base64.getMimeEncoder(76, "\r\n".getBytes(StandardCharsets.US_ASCII))
                .encodeToString(body.getBytes(StandardCharsets.UTF_8));
        String mime = "To: " + email + "\r\nFrom: " + sender + "\r\nSubject: " + encodedSubject
                + "\r\nMIME-Version: 1.0\r\nContent-Type: text/plain; charset=UTF-8"
                + "\r\nContent-Transfer-Encoding: base64\r\n\r\n" + encodedBody;
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(mime.getBytes(StandardCharsets.UTF_8));
        try {
            client.post().uri("https://gmail.googleapis.com/gmail/v1/users/me/messages/send")
                    .headers(h -> h.setBearerAuth(accessToken())).contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("raw", raw)).retrieve().toBodilessEntity();
        } catch (RestClientResponseException e) {
            LOG.warn("Gmail API rechazó el envío del código (HTTP {}).", e.getStatusCode().value());
            throw new IllegalStateException("No fue posible enviar el correo mediante Gmail API.");
        } catch (ResourceAccessException e) {
            LOG.warn("No se pudo conectar con Gmail API (error técnico: {}).", e.getClass().getSimpleName());
            throw new IllegalStateException("No fue posible conectar con Gmail API.");
        } catch (RuntimeException e) {
            LOG.warn("Falló el envío mediante Gmail API (error técnico: {}).", e.getClass().getSimpleName());
            throw new IllegalStateException("No fue posible enviar el correo mediante Gmail API.");
        }
    }

    private String accessToken() {
        AccessToken old = cachedAccess.get();
        if (old != null && old.expiresAt() > Instant.now().getEpochSecond() + 60) return old.value();
        byte[] stored = repository.googleRefreshToken();
        if (stored == null) throw new IllegalStateException("Gmail API aún no está autorizada. Completa la configuración OAuth.");
        String refresh = decrypt(stored);
        Map<?, ?> response;
        try {
            response = client.post().uri("https://oauth2.googleapis.com/token")
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form(Map.of("client_id", clientId,
                            "client_secret", clientSecret, "refresh_token", refresh, "grant_type", "refresh_token")))
                    .retrieve().body(Map.class);
        } catch (RestClientResponseException e) {
            LOG.warn("Google OAuth rechazó la renovación del token de Gmail (HTTP {}).", e.getStatusCode().value());
            throw new IllegalStateException("No fue posible renovar el acceso a Gmail.");
        } catch (ResourceAccessException e) {
            LOG.warn("No se pudo conectar con el servicio OAuth de Google (error técnico: {}).", e.getClass().getSimpleName());
            throw new IllegalStateException("No fue posible renovar el acceso a Gmail.");
        }
        if (response == null || response.get("access_token") == null) throw new IllegalStateException("Google OAuth no pudo renovar el acceso Gmail.");
        Object expiresIn = response.get("expires_in");
        long lifetime = expiresIn instanceof Number number ? number.longValue() : 3600L;
        AccessToken fresh = new AccessToken((String) response.get("access_token"), Instant.now().getEpochSecond() + lifetime);
        cachedAccess.set(fresh);
        return fresh.value();
    }

    private LinkedMultiValueMap<String, String> form(Map<String, String> values) {
        LinkedMultiValueMap<String, String> result = new LinkedMultiValueMap<>();
        values.forEach(result::add); return result;
    }
    private byte[] encrypt(String plain) {
        try {
            byte[] key = Base64.getDecoder().decode(encryptionKey);
            if (key.length != 32) throw new IllegalStateException("GOOGLE_TOKEN_ENCRYPTION_KEY debe ser Base64 de 32 bytes.");
            byte[] iv = new byte[12]; random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
            byte[] encrypted = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            return ByteBuffer.allocate(iv.length + encrypted.length).put(iv).put(encrypted).array();
        } catch (Exception e) { throw new IllegalStateException("No se pudo proteger la credencial OAuth."); }
    }
    private String decrypt(byte[] bytes) {
        try {
            byte[] key = Base64.getDecoder().decode(encryptionKey);
            ByteBuffer input = ByteBuffer.wrap(bytes); byte[] iv = new byte[12]; input.get(iv); byte[] cipherText = new byte[input.remaining()]; input.get(cipherText);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
            return new String(cipher.doFinal(cipherText), StandardCharsets.UTF_8);
        } catch (Exception e) { throw new IllegalStateException("No se pudo leer la credencial OAuth protegida."); }
    }
    private void requireSetupKey(String supplied) {
        if (setupKey == null || setupKey.isBlank() || supplied == null || !java.security.MessageDigest.isEqual(setupKey.getBytes(StandardCharsets.UTF_8), supplied.getBytes(StandardCharsets.UTF_8)))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Configuración OAuth no autorizada.");
    }
    private void requireOAuthConfig() {
        if (clientId == null || clientId.isBlank() || clientSecret == null || clientSecret.isBlank() || encryptionKey == null || encryptionKey.isBlank())
            throw new IllegalStateException("Falta configurar las credenciales OAuth y la clave de cifrado de Google.");
    }
    private static String enc(String s) { return java.net.URLEncoder.encode(s, StandardCharsets.UTF_8); }
    private record AccessToken(String value, long expiresAt) {}
}
