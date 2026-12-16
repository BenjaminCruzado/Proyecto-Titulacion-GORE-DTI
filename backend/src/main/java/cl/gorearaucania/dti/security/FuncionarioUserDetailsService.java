package cl.gorearaucania.dti.security;

import cl.gorearaucania.dti.modules.funcionario.entity.FuncionarioEntity;
import cl.gorearaucania.dti.modules.funcionario.repository.FuncionarioRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FuncionarioUserDetailsService implements UserDetailsService {
    private final FuncionarioRepository repository;
    public FuncionarioUserDetailsService(FuncionarioRepository repository) { this.repository = repository; }

    @Override
    @Transactional
    public UserDetails loadUserByUsername(String correo) {
        FuncionarioEntity f = repository.findByCorreoInstitucionalIgnoreCase(correo.trim())
                .orElseThrow(() -> new UsernameNotFoundException("Credenciales inválidas"));
        String role = rolDerivado(f);
        if (!java.util.Objects.equals(role, f.getRolSistema())) {
            f.setRolSistema(role);
        }
        if (role == null || !"Activo".equals(f.getEstadoOperativo()) || f.getPasswordHash() == null) {
            throw new UsernameNotFoundException("Credenciales inválidas");
        }
        return new FuncionarioPrincipal(f.getIdFuncionario(), f.getCorreoInstitucional(), nombre(f), role,
                f.getPasswordHash());
    }

    static String rolDerivado(FuncionarioEntity f) {
        if (f.getUnidadOrganizacional() == null || !Integer.valueOf(10).equals(f.getUnidadOrganizacional().getIdUnidadOrg())) return null;
        if ("PRACTICANTE".equals(f.getVinculoInstitucional())) return "Practicante";
        return "JefeDTI".equals(f.getRolSistema()) ? "JefeDTI" : "PersonalDTI";
    }
    private static String nombre(FuncionarioEntity f) {
        return java.util.stream.Stream.of(f.getPrimerNombre(), f.getSegundoNombre(), f.getPrimerApellido(), f.getSegundoApellido())
                .filter(s -> s != null && !s.isBlank()).collect(java.util.stream.Collectors.joining(" "));
    }
}
