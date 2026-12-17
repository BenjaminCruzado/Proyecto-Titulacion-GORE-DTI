package cl.gorearaucania.dti.security;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import cl.gorearaucania.dti.security.AuthRepository.EligibleFuncionario;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class PasswordStorageCostTest {
    @Mock AuthRepository repository;
    @Mock GmailApiService gmail;

    @Test
    void storesInitialPasswordWithProductionBcryptCostTwelve() {
        String email = "usuario.prueba@gore.cl";
        String password = "ClaveLocalSegura123";
        when(repository.eligible(email)).thenReturn(new EligibleFuncionario(8, email, "Usuario de prueba"));
        when(repository.setInitialPassword(eq(8), anyString())).thenReturn(true);

        PasswordEncoder productionEncoder = new SecurityConfiguration().passwordEncoder();
        AutenticacionService service = new AutenticacionService(repository, gmail, productionEncoder);
        service.establecerPasswordLocal(email, password, password);

        ArgumentCaptor<String> savedHash = ArgumentCaptor.forClass(String.class);
        verify(repository).setInitialPassword(eq(8), savedHash.capture());
        String hash = savedHash.getValue();
        assertTrue(hash.matches("^\\$2[aby]\\$12\\$[./A-Za-z0-9]{53}$"),
                "El hash almacenado debe ser BCrypt con factor de costo 12");
        assertTrue(productionEncoder.matches(password, hash),
                "El hash almacenado debe corresponder a la contraseña de prueba");
    }
}