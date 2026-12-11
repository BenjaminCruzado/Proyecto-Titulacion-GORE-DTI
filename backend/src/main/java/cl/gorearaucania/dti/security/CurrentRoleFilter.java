package cl.gorearaucania.dti.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Rechecks the current unit, vínculo and operational status on every authenticated request. */
@Component
public class CurrentRoleFilter extends OncePerRequestFilter {
    private final JdbcTemplate jdbc;
    public CurrentRoleFilter(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    @Override protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var context = SecurityContextHolder.getContext();
        if (context.getAuthentication() != null && context.getAuthentication().getPrincipal() instanceof FuncionarioPrincipal old) {
            List<CurrentUser> rows = jdbc.query("""
                    SELECT id_funcionario, correo_institucional,
                      concat_ws(' ',primer_nombre,segundo_nombre,primer_apellido,segundo_apellido) nombre,
                      CASE WHEN id_unidad_org=10 THEN CASE WHEN vinculo_institucional='PRACTICANTE'::public.funcionario_vinculo
                           THEN 'Practicante' WHEN rol_sistema='JefeDTI'::public.funcionario_rol_sistema
                           THEN 'JefeDTI' ELSE 'PersonalDTI' END ELSE NULL END rol,
                      estado_operativo::text estado
                    FROM public.funcionario WHERE id_funcionario=?
                    """, (rs,n)->new CurrentUser(rs.getInt("id_funcionario"),rs.getString("correo_institucional"),
                    rs.getString("nombre"),rs.getString("rol"),rs.getString("estado")), old.idFuncionario());
            CurrentUser current = rows.isEmpty() ? null : rows.getFirst();
            if (current != null) {
                jdbc.update("UPDATE public.funcionario SET rol_sistema=CAST(? AS public.funcionario_rol_sistema) WHERE id_funcionario=? AND rol_sistema IS DISTINCT FROM CAST(? AS public.funcionario_rol_sistema)", current.role(), current.id(), current.role());
            }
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
    private record CurrentUser(Integer id,String email,String name,String role,String status){}
}
