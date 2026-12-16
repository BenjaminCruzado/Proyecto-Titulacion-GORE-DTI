package cl.gorearaucania.dti.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Rechecks the current unit, vínculo and operational status on every authenticated request. */
@Component
public class CurrentRoleFilter extends OncePerRequestFilter {
    private final CurrentFuncionarioRoleService currentFuncionario;
    public CurrentRoleFilter(CurrentFuncionarioRoleService currentFuncionario) { this.currentFuncionario = currentFuncionario; }
    @Override protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var context = SecurityContextHolder.getContext();
        if (context.getAuthentication() != null && context.getAuthentication().getPrincipal() instanceof FuncionarioPrincipal old) {
            CurrentFuncionarioRoleService.CurrentUser current = currentFuncionario.refresh(old.idFuncionario()).orElse(null);
            if (current == null || current.role() == null || !"Activo".equals(current.status())) {
                context.setAuthentication(null);
                var session = request.getSession(false); if (session != null) session.invalidate();
            } else {
                if (!current.role().equals(old.rol()) || !current.email().equals(old.correo())
                        || !current.name().equals(old.nombre())) {
                    var auth = UsernamePasswordAuthenticationToken.authenticated(
                            new FuncionarioPrincipal(current.id(),current.email(),current.name(),current.role(),old.passwordHash()),
                            null, authorities(current.role()));
                    auth.setDetails(new WebAuthenticationDetailsSource().buildDetails(request)); context.setAuthentication(auth);
                }
            }
        }
        chain.doFilter(request,response);
    }
    static List<org.springframework.security.core.GrantedAuthority> authorities(String role) {
        if ("JefeDTI".equals(role)) return List.of(
                new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_JefeDTI"),
                new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_PersonalDTI"));
        return List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_"+role));
    }
}
