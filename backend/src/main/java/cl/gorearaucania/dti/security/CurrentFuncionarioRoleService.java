package cl.gorearaucania.dti.security;

import cl.gorearaucania.dti.modules.funcionario.entity.FuncionarioEntity;
import cl.gorearaucania.dti.modules.funcionario.repository.FuncionarioRepository;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Loads and normalizes the current funcionario role in one JPA transaction. */
@Service
public class CurrentFuncionarioRoleService {
    private final FuncionarioRepository funcionarios;

    public CurrentFuncionarioRoleService(FuncionarioRepository funcionarios) {
        this.funcionarios = funcionarios;
    }

    @Transactional
    public Optional<CurrentUser> refresh(Integer funcionarioId) {
        return funcionarios.findWithUnidadAndJefeDirectoByIdFuncionario(funcionarioId)
                .map(funcionario -> {
                    String role = FuncionarioUserDetailsService.rolDerivado(funcionario);
                    if (!java.util.Objects.equals(role, funcionario.getRolSistema())) {
                        funcionario.setRolSistema(role);
                    }
                    return new CurrentUser(funcionario.getIdFuncionario(), funcionario.getCorreoInstitucional(),
                            nombre(funcionario), role, funcionario.getEstadoOperativo());
                });
    }

    private static String nombre(FuncionarioEntity funcionario) {
        return java.util.stream.Stream.of(funcionario.getPrimerNombre(), funcionario.getSegundoNombre(),
                        funcionario.getPrimerApellido(), funcionario.getSegundoApellido())
                .filter(value -> value != null && !value.isBlank())
                .collect(java.util.stream.Collectors.joining(" "));
    }

    public record CurrentUser(Integer id, String email, String name, String role, String status) { }
}
