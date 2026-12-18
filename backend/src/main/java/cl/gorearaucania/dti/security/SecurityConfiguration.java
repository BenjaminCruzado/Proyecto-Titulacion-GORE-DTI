package cl.gorearaucania.dti.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfiguration {
    @Bean PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(12); }

    @Bean DaoAuthenticationProvider daoAuthenticationProvider(FuncionarioUserDetailsService users, PasswordEncoder encoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(users);
        provider.setPasswordEncoder(encoder);
        return provider;
    }

    @Bean AuthenticationManager authenticationManager(DaoAuthenticationProvider provider) {
        return new ProviderManager(provider);
    }

    @Bean SecurityContextRepository securityContextRepository() { return new HttpSessionSecurityContextRepository(); }

    @Bean FilterRegistrationBean<CurrentRoleFilter> currentRoleFilterRegistration(CurrentRoleFilter filter) {
        FilterRegistrationBean<CurrentRoleFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false); // This filter must run after Spring restores the session SecurityContext.
        return registration;
    }

    @Bean SecurityFilterChain securityFilterChain(HttpSecurity http, CurrentRoleFilter currentRoleFilter,
                                                   SecurityContextRepository repository) throws Exception {
        http.securityContext(context -> context.securityContextRepository(repository))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED)
                        .sessionFixation(fixation -> fixation.migrateSession()))
                .csrf(csrf -> csrf.spa()
                        .ignoringRequestMatchers(request -> "POST".equals(request.getMethod())
                                && "/api/solicitudes-ficha".equals(request.getServletPath())))
                .formLogin(form -> form.disable()).httpBasic(basic -> basic.disable())
                .logout(logout -> logout.disable())
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.POST, "/api/solicitudes-ficha").permitAll()
                        .requestMatchers("/api/auth/login", "/api/auth/verification/request", "/api/auth/verification/verify",
                                "/api/auth/password/initial", "/api/auth/password/initial/verified",
                                "/api/auth/google/callback", "/api/auth/csrf").permitAll()
                        .requestMatchers("/api/auth/logout").authenticated()
                        .requestMatchers("/api/support/gmail/callback").permitAll()
                        .requestMatchers("/api/support/gmail/**").hasRole("PersonalDTI")
                        .requestMatchers("/api/support/tickets/**").hasAnyRole("PersonalDTI", "JefeDTI", "Practicante")
                        .requestMatchers("/api/support/alerts/**").hasAnyRole("PersonalDTI", "JefeDTI", "Practicante")
                        .requestMatchers("/api/support/sla-config/**").hasAnyRole("PersonalDTI", "JefeDTI")
                        .requestMatchers(HttpMethod.GET, "/api/induccion/**").hasAnyRole("PersonalDTI", "JefeDTI", "Practicante")
                        .requestMatchers("/api/induccion/**").hasAnyRole("PersonalDTI", "JefeDTI")
                        .requestMatchers(HttpMethod.GET, "/actuator/health/**").permitAll()
                        .requestMatchers("/api/modulo3/**", "/api/licitaciones/**", "/api/contratos/**", "/api/alertas/**",
                                "/api/expedientes/**", "/api/integraciones/google-drive/**")
                                .hasRole("JefeDTI")
                        .requestMatchers("/api/auth/google/authorize").permitAll()
                        .requestMatchers("/api/solicitudes-ficha/**").hasRole("PersonalDTI")
                        .requestMatchers("/api/sistemas-institucionales/**").hasRole("PersonalDTI")
                        .requestMatchers(HttpMethod.GET, "/api/bodega/activos/candidatos-ingreso").hasAnyRole("PersonalDTI", "JefeDTI")
                        .requestMatchers(HttpMethod.GET, "/api/activos/validar-serie").hasAnyRole("PersonalDTI", "JefeDTI")
                        .requestMatchers(HttpMethod.GET, "/api/bodega/activos", "/api/bodega/activos/*",
                                "/api/bodega/catalogos", "/api/bodega/metricas")
                                .hasAnyRole("PersonalDTI", "JefeDTI", "Practicante")
                        .requestMatchers(HttpMethod.GET, "/api/funcionarios/*/equipamiento/historial").hasAnyRole("PersonalDTI", "JefeDTI")
                        .requestMatchers(HttpMethod.GET, "/api/activos/*", "/api/activos/*/historial",
                                "/api/activos/stock", "/api/activos/dashboard",
                                "/api/activos/catalogos", "/api/asignaciones/vigentes",
                                "/api/funcionarios/*/equipamiento").hasAnyRole("PersonalDTI", "JefeDTI", "Practicante")
                        .requestMatchers(HttpMethod.GET, "/api/correcciones-asignacion/**",
                                "/api/activos/*/hoja-vida").hasAnyRole("PersonalDTI", "Practicante")
                        .requestMatchers(HttpMethod.GET, "/api/licencias/**", "/api/proveedores/**")
                                .hasAnyRole("PersonalDTI", "Practicante")
                        .requestMatchers("/api/bodega/**").hasAnyRole("PersonalDTI", "JefeDTI")
                        .requestMatchers(HttpMethod.POST, "/api/activos", "/api/activos/**",
                                "/api/funcionarios/*/equipamiento/asignaciones",
                                "/api/asignaciones/*/devolucion").hasAnyRole("PersonalDTI", "JefeDTI")
                        .requestMatchers(HttpMethod.PUT, "/api/activos/**").hasAnyRole("PersonalDTI", "JefeDTI")
                        .requestMatchers(HttpMethod.GET, "/api/funcionarios/validar-identificadores", "/api/grupos-correo/**").hasRole("PersonalDTI")
                        .requestMatchers(HttpMethod.GET, "/api/funcionarios/*/accesos/methasys").hasRole("PersonalDTI")
                        .requestMatchers(HttpMethod.PATCH, "/api/funcionarios/*/accesos").hasRole("PersonalDTI")
                        .requestMatchers("/api/funcionarios/*/accesos/historial").hasRole("PersonalDTI")
                        .requestMatchers(HttpMethod.POST, "/api/**").hasRole("PersonalDTI")
                        .requestMatchers(HttpMethod.PUT, "/api/**").hasRole("PersonalDTI")
                        .requestMatchers(HttpMethod.PATCH, "/api/**").hasRole("PersonalDTI")
                        .requestMatchers(HttpMethod.DELETE, "/api/**").hasRole("PersonalDTI")
                        .anyRequest().authenticated())
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint((request,response,ex)->response.sendError(401))
                        .accessDeniedHandler((request,response,ex)->response.sendError(403)))
                .addFilterAfter(currentRoleFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }
}
