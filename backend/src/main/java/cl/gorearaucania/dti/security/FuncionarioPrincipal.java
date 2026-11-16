package cl.gorearaucania.dti.security;

import java.util.Collection;
import java.util.List;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

public record FuncionarioPrincipal(Integer idFuncionario, String correo, String nombre,
                                   String rol, String passwordHash) implements UserDetails {
    @Override public Collection<? extends GrantedAuthority> getAuthorities() {
        return rol == null ? List.of() : List.of(new SimpleGrantedAuthority("ROLE_" + rol));
    }
    @Override public String getPassword() { return passwordHash; }
    @Override public String getUsername() { return correo; }
    @Override public boolean isAccountNonExpired() { return true; }
    @Override public boolean isAccountNonLocked() { return true; }
    @Override public boolean isCredentialsNonExpired() { return true; }
    @Override public boolean isEnabled() { return rol != null; }
}
