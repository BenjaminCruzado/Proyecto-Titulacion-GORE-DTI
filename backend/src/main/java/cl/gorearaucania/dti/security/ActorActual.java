package cl.gorearaucania.dti.security;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.server.ResponseStatusException;

public final class ActorActual {
    private ActorActual() {}
    public static Integer idFuncionario() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof FuncionarioPrincipal p) return p.idFuncionario();
        throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Se requiere una sesión de funcionario.");
    }
}
