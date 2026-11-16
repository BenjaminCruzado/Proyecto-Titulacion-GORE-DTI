package cl.gorearaucania.dti.security;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.OffsetDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class AutenticacionServiceTest {
    @Mock AuthRepository repository;
    @Mock GmailApiService gmail;
    AutenticacionService service;
    @BeforeEach void setup() {
        service = new AutenticacionService(repository, gmail, new BCryptPasswordEncoder(4));
        ReflectionTestUtils.setField(service, "pepper", "test-pepper-not-production");
        ReflectionTestUtils.setField(service, "codeTtl", java.time.Duration.ofMinutes(10));
        ReflectionTestUtils.setField(service, "maxAttempts", 5);
        ReflectionTestUtils.setField(service, "resendSeconds", 60L);
    }

    @Test void emiteCodigoAleatorioAlCorreoCanonicoYAlmacenaSoloHmac() {
        when(repository.eligible("a@gore.cl")).thenReturn(new AuthRepository.EligibleFuncionario(8,"a@gore.cl","Persona"));
        when(repository.ultimoCodigo(8)).thenReturn(null);
        service.solicitarCodigo("a@gore.cl");
        ArgumentCaptor<String> hash = ArgumentCaptor.forClass(String.class);
        verify(repository).crearCodigo(eq(8), hash.capture(), any());
        ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
        verify(gmail).sendVerificationCode(eq("a@gore.cl"), code.capture(), eq(10));
        assertTrue(code.getValue().matches("\\d{6}"));
        assertNotEquals(code.getValue(), hash.getValue());
        assertEquals(64, hash.getValue().length());
        verify(repository).invalidarCodigos(8);
    }

    @Test void codigoUnicoEstableceBCryptYSeConsume() throws Exception {
        when(repository.eligible("a@gore.cl")).thenReturn(new AuthRepository.EligibleFuncionario(8,"a@gore.cl","Persona"));
        when(repository.setInitialPassword(eq(8), anyString())).thenReturn(true);
        String code = "012345";
        String hmac = hmac(code);
        when(repository.latestCode(8)).thenReturn(new AuthRepository.Verification(11,hmac,OffsetDateTime.now().plusMinutes(2),0,null,null));
        service.establecerPassword("a@gore.cl", code, "ClaveSegura123!");
        ArgumentCaptor<String> passwordHash = ArgumentCaptor.forClass(String.class);
        verify(repository).setInitialPassword(eq(8), passwordHash.capture());
        assertNotEquals("ClaveSegura123!", passwordHash.getValue());
        assertTrue(new BCryptPasswordEncoder(4).matches("ClaveSegura123!", passwordHash.getValue()));
        verify(repository).consume(11);
    }

    @Test void codigoIncorrectoAumentaIntentosYNoEstableceClave() {
        when(repository.eligible("a@gore.cl")).thenReturn(new AuthRepository.EligibleFuncionario(8,"a@gore.cl","Persona"));
        when(repository.latestCode(8)).thenReturn(new AuthRepository.Verification(11,"0".repeat(64),OffsetDateTime.now().plusMinutes(2),0,null,null));
        assertThrows(ResponseStatusException.class, () -> service.establecerPassword("a@gore.cl","999999","ClaveSegura123!"));
        verify(repository).incrementAttempts(11);
        verify(repository, never()).setInitialPassword(anyInt(), anyString());
    }

    @Test void verificarCodigoNoLoConsumeAntesDeGuardarLaClave() throws Exception {
        String code="381204";
        when(repository.eligible("a@gore.cl")).thenReturn(new AuthRepository.EligibleFuncionario(8,"a@gore.cl","Persona"));
        when(repository.latestCode(8)).thenReturn(new AuthRepository.Verification(15,hmac(code),OffsetDateTime.now().plusMinutes(2),0,null,null));
        service.verificarCodigo("a@gore.cl",code);
        verify(repository,never()).consume(15);
        verify(repository,never()).setInitialPassword(anyInt(),anyString());
    }

    @Test void noEnviaSiLaCuentaNoEsElegible() {
        when(repository.eligible("externo@gore.cl")).thenReturn(null);
        service.solicitarCodigo("externo@gore.cl");
        verifyNoInteractions(gmail);
        verify(repository, never()).crearCodigo(anyInt(), anyString(), any());
    }

    @Test void modoLocalCreaPasswordBCryptSoloParaFuncionarioElegibleSinCodigoNiCorreo() {
        when(repository.eligible("a@gore.cl")).thenReturn(new AuthRepository.EligibleFuncionario(8,"a@gore.cl","Persona"));
        when(repository.setInitialPassword(eq(8), anyString())).thenReturn(true);

        service.establecerPasswordLocal("a@gore.cl", "ClaveLocalSegura123", "ClaveLocalSegura123");

        ArgumentCaptor<String> hash = ArgumentCaptor.forClass(String.class);
        verify(repository).setInitialPassword(eq(8), hash.capture());
        assertTrue(new BCryptPasswordEncoder(4).matches("ClaveLocalSegura123", hash.getValue()));
        verify(gmail, never()).sendVerificationCode(anyString(), anyString(), anyInt());
        verify(repository, never()).latestCode(anyInt());
    }

    @Test void modoLocalRechazaConfirmacionDistintaSinConsultarNiModificarFuncionario() {
        assertThrows(ResponseStatusException.class,
                () -> service.establecerPasswordLocal("a@gore.cl", "ClaveLocalSegura123", "OtraClaveLocal123"));
        verifyNoInteractions(repository, gmail);
    }

    @Test void modoLocalRechazaCuentaFueraDeCondicionesYNoSobrescribePasswordExistente() {
        when(repository.eligible("externo@gore.cl")).thenReturn(null);
        assertThrows(ResponseStatusException.class,
                () -> service.establecerPasswordLocal("externo@gore.cl", "ClaveLocalSegura123", "ClaveLocalSegura123"));
        verify(repository, never()).setInitialPassword(anyInt(), anyString());
        verifyNoInteractions(gmail);
    }

    private String hmac(String code) throws Exception {
        javax.crypto.Mac mac=javax.crypto.Mac.getInstance("HmacSHA256");
        mac.init(new javax.crypto.spec.SecretKeySpec("test-pepper-not-production".getBytes(java.nio.charset.StandardCharsets.UTF_8),"HmacSHA256"));
        return java.util.HexFormat.of().formatHex(mac.doFinal(code.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }
}
