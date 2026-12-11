package cl.gorearaucania.dti.security;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import cl.gorearaucania.dti.modules.funcionario.entity.FuncionarioEntity;
import cl.gorearaucania.dti.modules.funcionario.entity.UnidadOrganizacionalEntity;
import cl.gorearaucania.dti.modules.funcionario.repository.FuncionarioRepository;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

class FuncionarioUserDetailsServiceTest {
    @Test void asignaAutomaticamentePersonalEnUnidadDiez() {
        assertEquals("PersonalDTI", FuncionarioUserDetailsService.rolDerivado(funcionario(10,"CONTRATA")));
    }
    @Test void asignaAutomaticamentePracticanteSoloEnUnidadDiez() {
        assertEquals("Practicante", FuncionarioUserDetailsService.rolDerivado(funcionario(10,"PRACTICANTE")));
        assertNull(FuncionarioUserDetailsService.rolDerivado(funcionario(11,"PRACTICANTE")));
    }
    @Test void conservaLaDistincionJefeDtiEnUnidadDiez() {
        FuncionarioEntity jefe=funcionario(10,"CONTRATA");when(jefe.getRolSistema()).thenReturn("JefeDTI");
        assertEquals("JefeDTI",FuncionarioUserDetailsService.rolDerivado(jefe));
        assertEquals("PersonalDTI",FuncionarioUserDetailsService.rolDerivado(funcionario(10,"CONTRATA")));
    }

    @Test void cargaCuentaActivaYActualizaRolAntesDeAutenticar() {
        FuncionarioRepository repository=mock(FuncionarioRepository.class); JdbcTemplate jdbc=mock(JdbcTemplate.class);
        FuncionarioEntity f=funcionario(10,"PRACTICANTE");
        when(f.getIdFuncionario()).thenReturn(12); when(f.getCorreoInstitucional()).thenReturn("p@gore.cl");
        when(f.getPrimerNombre()).thenReturn("Persona"); when(f.getPrimerApellido()).thenReturn("DTI");
        when(f.getEstadoOperativo()).thenReturn("Activo"); when(f.getPasswordHash()).thenReturn("bcrypt");
        when(repository.findByCorreoInstitucionalIgnoreCase("p@gore.cl")).thenReturn(Optional.of(f));
        var users=new FuncionarioUserDetailsService(repository,jdbc);
        var principal=(FuncionarioPrincipal)users.loadUserByUsername("p@gore.cl");
        assertEquals(12,principal.idFuncionario()); assertEquals("Practicante",principal.rol());
        verify(jdbc).update(contains("UPDATE public.funcionario SET rol_sistema"),eq("p@gore.cl"));
    }

    @Test void cargaJefeDtiSinRebajarloAPersonalDti() {
        FuncionarioRepository repository=mock(FuncionarioRepository.class);JdbcTemplate jdbc=mock(JdbcTemplate.class);
        FuncionarioEntity f=funcionario(10,"CONTRATA");when(f.getIdFuncionario()).thenReturn(19);when(f.getCorreoInstitucional()).thenReturn("jefe@gore.cl");
        when(f.getPrimerNombre()).thenReturn("Jefe");when(f.getPrimerApellido()).thenReturn("DTI");when(f.getRolSistema()).thenReturn("JefeDTI");
        when(f.getEstadoOperativo()).thenReturn("Activo");when(f.getPasswordHash()).thenReturn("bcrypt");when(repository.findByCorreoInstitucionalIgnoreCase("jefe@gore.cl")).thenReturn(Optional.of(f));
        var principal=(FuncionarioPrincipal)new FuncionarioUserDetailsService(repository,jdbc).loadUserByUsername("jefe@gore.cl");
        assertEquals("JefeDTI",principal.rol());assertTrue(principal.getAuthorities().stream().anyMatch(a->a.getAuthority().equals("ROLE_JefeDTI")));
        assertTrue(principal.getAuthorities().stream().anyMatch(a->a.getAuthority().equals("ROLE_PersonalDTI")));
    }

    @Test void rechazaEstadoNoActivo() {
        FuncionarioRepository repository=mock(FuncionarioRepository.class); JdbcTemplate jdbc=mock(JdbcTemplate.class);
        FuncionarioEntity f=funcionario(10,"CONTRATA");
        when(f.getCorreoInstitucional()).thenReturn("x@gore.cl"); when(f.getRolSistema()).thenReturn("PersonalDTI");
        when(f.getEstadoOperativo()).thenReturn("Desactivado"); when(f.getPasswordHash()).thenReturn("bcrypt");
        when(repository.findByCorreoInstitucionalIgnoreCase("x@gore.cl")).thenReturn(Optional.of(f));
        assertThrows(UsernameNotFoundException.class,()->new FuncionarioUserDetailsService(repository,jdbc).loadUserByUsername("x@gore.cl"));
    }

    @Test void autoridadDeJefeConservaElRolYHeredaPermisosDtiExistentes() {
        FuncionarioPrincipal jefe=new FuncionarioPrincipal(4,"jefe@gore.cl","Jefe DTI","JefeDTI","hash");
        assertTrue(jefe.getAuthorities().stream().anyMatch(a->a.getAuthority().equals("ROLE_JefeDTI")));
        assertTrue(jefe.getAuthorities().stream().anyMatch(a->a.getAuthority().equals("ROLE_PersonalDTI")));
    }

    private static FuncionarioEntity funcionario(int unit,String vinculo) {
        FuncionarioEntity f=mock(FuncionarioEntity.class); UnidadOrganizacionalEntity u=mock(UnidadOrganizacionalEntity.class);
        when(f.getUnidadOrganizacional()).thenReturn(u); when(u.getIdUnidadOrg()).thenReturn(unit);
        when(f.getVinculoInstitucional()).thenReturn(vinculo); return f;
    }
}
