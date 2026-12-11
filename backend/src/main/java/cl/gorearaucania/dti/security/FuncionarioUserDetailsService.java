package cl.gorearaucania.dti.security;

import cl.gorearaucania.dti.modules.funcionario.entity.FuncionarioEntity;
import cl.gorearaucania.dti.modules.funcionario.repository.FuncionarioRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.jdbc.core.JdbcTemplate;

@Service
public class FuncionarioUserDetailsService implements UserDetailsService {
    private final FuncionarioRepository repository;
    private final JdbcTemplate jdbc;
    public FuncionarioUserDetailsService(FuncionarioRepository repository, JdbcTemplate jdbc) { this.repository = repository; this.jdbc = jdbc; }

    @Override
    public UserDetails loadUserByUsername(String correo) {
        jdbc.update("""
                UPDATE public.funcionario SET rol_sistema=CASE
                  WHEN id_unidad_org=10 AND vinculo_institucional='PRACTICANTE'::public.funcionario_vinculo THEN 'Practicante'::public.funcionario_rol_sistema
                  WHEN id_unidad_org=10 AND rol_sistema='JefeDTI'::public.funcionario_rol_sistema THEN 'JefeDTI'::public.funcionario_rol_sistema
                  WHEN id_unidad_org=10 THEN 'PersonalDTI'::public.funcionario_rol_sistema
                  ELSE NULL END
                WHERE lower(btrim(correo_institucional))=lower(btrim(?))
                """, correo);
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
