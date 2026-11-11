package cl.gorearaucania.dti.modules.solicitud.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.test.util.ReflectionTestUtils;

class JanisSharedSecretFilterTest {
    private JanisSharedSecretFilter filter;

    @BeforeEach
    void setUp() {
        filter = new JanisSharedSecretFilter();
        ReflectionTestUtils.setField(filter, "configuredSecret", "test-secret-123");
    }

    @Test
    void aceptaSecretoCorrectoEnRutaProtegida() throws Exception {
        var request = solicitud("POST", "/api/solicitudes-ficha");
        request.addHeader("X-JanIS-Secret", "test-secret-123");
        var response = new MockHttpServletResponse();
        FilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertEquals(200, response.getStatus());
        assertEquals(1, ((MockFilterChain) chain).getRequest() == null ? 0 : 1);
    }

    @Test
    void rechazaSecretoAusenteOIncorrecto() throws Exception {
        var missingResponse = new MockHttpServletResponse();
        filter.doFilter(solicitud("POST", "/api/solicitudes-ficha"), missingResponse, new MockFilterChain());
        assertEquals(401, missingResponse.getStatus());

        var badRequest = solicitud("POST", "/api/solicitudes-ficha");
        badRequest.addHeader("X-Janis-Secret", "incorrecto");
        var badResponse = new MockHttpServletResponse();
        filter.doFilter(badRequest, badResponse, new MockFilterChain());
        assertEquals(401, badResponse.getStatus());
        assertTrue(badResponse.getContentAsString().contains("Credencial"));
    }

    @Test
    void devuelve503SiElSecretoNoEstaConfigurado() throws Exception {
        ReflectionTestUtils.setField(filter, "configuredSecret", " ");
        var response = new MockHttpServletResponse();

        filter.doFilter(solicitud("POST", "/api/solicitudes-ficha"), response, new MockFilterChain());

        assertEquals(503, response.getStatus());
    }

    @Test
    void noInterfiereConOtrasRutas() throws Exception {
        var response = new MockHttpServletResponse();
        filter.doFilter(solicitud("GET", "/api/funcionarios"), response, new MockFilterChain());
        assertEquals(200, response.getStatus());
    }

    private static MockHttpServletRequest solicitud(String method, String path) {
        var request = new MockHttpServletRequest(method, path);
        request.setServletPath(path);
        return request;
    }
}
