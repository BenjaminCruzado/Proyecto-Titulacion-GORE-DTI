package cl.gorearaucania.dti.modules.induccion;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import cl.gorearaucania.dti.modules.induccion.dto.InduccionDtos.CategoriaCreadaDto;
import cl.gorearaucania.dti.modules.induccion.dto.InduccionDtos.CategoriaDto;
import cl.gorearaucania.dti.modules.induccion.service.InduccionService;
import cl.gorearaucania.dti.security.FuncionarioPrincipal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

@WebMvcTest(controllers = cl.gorearaucania.dti.modules.induccion.controller.InduccionController.class)
@Import({InduccionControllerSecurityTest.TestSecurity.class,
        cl.gorearaucania.dti.modules.induccion.controller.InduccionController.class})
class InduccionControllerSecurityTest {
    @Autowired MockMvc mvc;
    @MockitoBean InduccionService service;

    @Test void practitionerCanReadButCannotCreateCategoriesOrFichas() throws Exception {
        mvc.perform(get("/api/induccion/categorias").with(asRole("Practicante")))
                .andExpect(status().isOk());
        mvc.perform(post("/api/induccion/categorias").with(asRole("Practicante"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nombreCategoria\":\"Correo\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/induccion/fichas").with(asRole("Practicante"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"titulo":"Ficha","bajadaResumen":"Resumen","categoriaIds":[],
                                 "urlManualExterno":null,"estadoFicha":"Publicado"}
                                """))
                .andExpect(status().isForbidden());
        verify(service, never()).crearCategoria(anyString());
        verify(service, never()).crearFicha(any(), anyInt());
    }

    @Test void bothDtiAdministratorRolesCanCreateCategories() throws Exception {
        when(service.crearCategoria("Correo")).thenReturn(new CategoriaCreadaDto(new CategoriaDto(1, "Correo", null), true));
        for (String role : new String[] {"PersonalDTI", "JefeDTI"}) {
            mvc.perform(post("/api/induccion/categorias").with(asRole(role))
                            .contentType(MediaType.APPLICATION_JSON).content("{\"nombreCategoria\":\"Correo\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.categoria.nombreCategoria").value("Correo"));
        }
        verify(service, times(2)).crearCategoria("Correo");
    }

    @Test void createFichaEndpointReturnsBadRequestForNonexistentCategory() throws Exception {
        when(service.crearFicha(any(), anyInt())).thenThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Una o más categorías indicadas no existen."));
        mvc.perform(post("/api/induccion/fichas").with(asRole("PersonalDTI"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"titulo":"Ficha","bajadaResumen":"Resumen","categoriaIds":[2147483647],
                                 "urlManualExterno":null,"estadoFicha":"Publicado"}
                                """))
                .andExpect(status().isBadRequest());
        verify(service).crearFicha(any(), anyInt());
    }

    @Test void editFichaEndpointReturnsBadRequestForNonexistentCategory() throws Exception {
        when(service.editarFicha(eq(7), any())).thenThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Una o más categorías indicadas no existen."));
        mvc.perform(put("/api/induccion/fichas/7").with(asRole("JefeDTI"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"titulo":"Ficha","bajadaResumen":"Resumen","categoriaIds":[2147483647],
                                 "urlManualExterno":null,"estadoFicha":"Publicado"}
                                """))
                .andExpect(status().isBadRequest());
        verify(service).editarFicha(eq(7), any());
    }

    private RequestPostProcessor asRole(String role) {
        var principal = new FuncionarioPrincipal(41, "dti@example.invalid", "Usuario prueba", role, "hash");
        Authentication authentication = UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities());
        return SecurityMockMvcRequestPostProcessors.authentication(authentication);
    }

    @Configuration
    @EnableMethodSecurity
    @EnableWebSecurity
    static class TestSecurity {
        @Bean SecurityFilterChain testSecurityChain(HttpSecurity http) throws Exception {
            return http.authorizeHttpRequests(auth -> auth.anyRequest().authenticated())
                    .csrf(csrf -> csrf.disable()).build();
        }
    }
}
