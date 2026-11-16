package cl.gorearaucania.dti.security;

import cl.gorearaucania.dti.security.AuthRepository.EligibleFuncionario;
import cl.gorearaucania.dti.security.AuthRepository.Verification;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.OffsetDateTime;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Service
public class AutenticacionService {
    private static final Logger LOG = LoggerFactory.getLogger(AutenticacionService.class);
    private final AuthRepository repository;
    private final GmailApiService gmail;
    private final PasswordEncoder encoder;
    private final SecureRandom random = new SecureRandom();
    @Value("${auth.verification.code-ttl:10m}") private Duration codeTtl;
    @Value("${auth.verification.max-attempts:5}") private int maxAttempts;
    @Value("${auth.verification.resend-seconds:60}") private long resendSeconds;
    @Value("${auth.verification.pepper:}") private String pepper;

    public AutenticacionService(AuthRepository repository, GmailApiService gmail, PasswordEncoder encoder) {
        this.repository = repository; this.gmail = gmail; this.encoder = encoder;
    }

    @Transactional
    public void solicitarCodigo(String email) {
        if (email == null || email.isBlank()) return;
        EligibleFuncionario funcionario = repository.eligible(email.trim());
        if (funcionario == null) return;
        OffsetDateTime last = repository.ultimoCodigo(funcionario.id());
        if (last != null && last.isAfter(OffsetDateTime.now().minusSeconds(resendSeconds))) return;
        String code = "%06d".formatted(random.nextInt(1_000_000));
        String hash = hmac(code);
        repository.invalidarCodigos(funcionario.id());
        repository.crearCodigo(funcionario.id(), hash, OffsetDateTime.now().plus(codeTtl));
        try { gmail.sendVerificationCode(funcionario.email(), code, Math.max(1, (int) Math.ceil(codeTtl.toSeconds() / 60.0))); }
        catch (RuntimeException e) {
            LOG.warn("No se pudo completar el envío del código de verificación (error técnico: {}).",
                    e.getClass().getSimpleName());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "No fue posible enviar el correo de verificación. Intenta más tarde.");
        }
    }

    @Transactional
    public void verificarCodigo(String email, String code) {
        EligibleFuncionario f = repository.eligible(email == null ? "" : email.trim());
        if (f == null) throw invalidCode();
        Verification verification = repository.latestCode(f.id());
        validarCodigo(verification, code);
    }

    /** Local prototype setup: no email, OAuth or verification code is involved. */
    @Transactional
    public void establecerPasswordLocal(String email, String password, String confirmation) {
        if (password == null || !password.equals(confirmation)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Las contraseñas no coinciden.");
        }
        validarLongitudPassword(password);
        EligibleFuncionario funcionario = repository.eligible(email == null ? "" : email.trim());
        if (funcionario == null || !repository.setInitialPassword(funcionario.id(), encoder.encode(password))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "No se pudo crear la contraseña. Verifica que el funcionario esté activo, pertenezca al DTI y aún no tenga contraseña.");
        }
    }

    @Transactional
    public void establecerPassword(String email, String code, String password) {
        EligibleFuncionario f = repository.eligible(email == null ? "" : email.trim());
        if (f == null) throw invalidCode();
        Verification verification = repository.latestCode(f.id());
        validarCodigo(verification, code);
        validarLongitudPassword(password);
        if (!repository.setInitialPassword(f.id(), encoder.encode(password))) throw invalidCode();
        repository.consume(verification.id());
    }

    private static void validarLongitudPassword(String password) {
        if (password == null || password.length() < 12 || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La contraseña debe tener al menos 12 caracteres y no superar 72 bytes.");
        }
    }

    private void validarCodigo(Verification verification, String code) {
        if (verification == null || verification.usedAt() != null || verification.invalidatedAt() != null
                || verification.expires().isBefore(OffsetDateTime.now()) || verification.attempts() >= maxAttempts) throw invalidCode();
        if (code == null || !java.security.MessageDigest.isEqual(verification.hash().trim().getBytes(StandardCharsets.UTF_8), hmac(code.trim()).getBytes(StandardCharsets.UTF_8))) {
            repository.incrementAttempts(verification.id()); throw invalidCode();
        }
    }

    private String hmac(String code) {
        if (pepper == null || pepper.isBlank()) throw new IllegalStateException("AUTH_VERIFICATION_PEPPER no está configurado.");
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(pepper.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return java.util.HexFormat.of().formatHex(mac.doFinal(code.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) { throw new IllegalStateException("No se pudo procesar el código de verificación."); }
    }
    private static ResponseStatusException invalidCode() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "El código no es válido o venció. Solicita uno nuevo.");
    }
}
