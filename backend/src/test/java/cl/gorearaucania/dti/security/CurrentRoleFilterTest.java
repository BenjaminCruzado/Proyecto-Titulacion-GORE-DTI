package cl.gorearaucania.dti.security;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class CurrentRoleFilterTest {
    @Test void jefeConservaElRolDiferenciadoYLaCompatibilidadDePermisosDti(){
        var authorities=CurrentRoleFilter.authorities("JefeDTI").stream().map(org.springframework.security.core.GrantedAuthority::getAuthority).toList();
        assertTrue(authorities.contains("ROLE_JefeDTI"));assertTrue(authorities.contains("ROLE_PersonalDTI"));
    }
    @Test void practicanteNoRecibeAutoridadPersonalDti(){
        var authorities=CurrentRoleFilter.authorities("Practicante").stream().map(org.springframework.security.core.GrantedAuthority::getAuthority).toList();
        assertEquals(java.util.List.of("ROLE_Practicante"),authorities);
    }
}
