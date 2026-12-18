package cl.gorearaucania.dti.modules.solicitud;

import static org.junit.jupiter.api.Assertions.*;

import cl.gorearaucania.dti.modules.solicitud.dto.RecepcionSolicitudFichaRequest;
import cl.gorearaucania.dti.modules.solicitud.repository.SolicitudFichaRepository;
import cl.gorearaucania.dti.modules.solicitud.repository.SolicitudFichaJpaRepository;
import cl.gorearaucania.dti.modules.solicitud.repository.SolicitudJpaQuery;
import cl.gorearaucania.dti.modules.solicitud.repository.SolicitudAprobacionRepository;
import cl.gorearaucania.dti.modules.solicitud.service.SolicitudFichaService;
import cl.gorearaucania.dti.modules.solicitud.service.SolicitudPreparacionService;
import tools.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Bean;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({SolicitudJpaQuery.class, SolicitudFichaRepository.class, SolicitudFichaService.class,
        SolicitudPreparacionService.class, SolicitudAprobacionRepository.class,
        SolicitudFichaJpaPostgresIntegrationTest.JsonConfig.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class SolicitudFichaJpaPostgresIntegrationTest {
    @TestConfiguration static class JsonConfig {
        @Bean ObjectMapper objectMapper() { return new ObjectMapper(); }
    }
    @Container static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired JdbcTemplate jdbc;
    @Autowired SolicitudFichaService fichaService;
    @Autowired SolicitudPreparacionService preparacionService;
    @Autowired SolicitudFichaJpaRepository fichaJpaRepository;
    @Autowired SolicitudAprobacionRepository aprobacionRepository;
    @Autowired PlatformTransactionManager transactionManager;
    @Autowired ObjectMapper mapper;

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        properties.add("spring.datasource.username", POSTGRES::getUsername);
        properties.add("spring.datasource.password", POSTGRES::getPassword);
        properties.add("spring.flyway.url", POSTGRES::getJdbcUrl);
        properties.add("spring.flyway.user", POSTGRES::getUsername);
        properties.add("spring.flyway.password", POSTGRES::getPassword);
        properties.add("GORE_DTI_APP_PASSWORD", POSTGRES::getPassword);
    }

    @Test void janisPayloadRemainsUnchangedWhenDtiPreparationIsSavedAndReadThroughJpa() throws Exception {
        String requestCode = "JPA-" + UUID.randomUUID();
        var received = fichaService.recibir(new RecepcionSolicitudFichaRequest(requestCode, "Habilitación",
                mapper.readTree("""
                        {"usuario":{"rut":"12345678-5","nombre":"Ana"},"accesos":[{"codigo":"SYS-1"}]}
                        """)));
        int id = received.solicitud().idSolicitud();
        String originalBefore = jdbc.queryForObject("SELECT datos_json_recibidos::text FROM public.solicitud_ficha WHERE id_solicitud=?", String.class, id);

        var saved = preparacionService.guardar(id,
                mapper.readTree("""
                        {"schemaVersion":2,"revision":0,"usuario":{"cargo":"Analista DTI"},"accesosAgregados":[]}
                        """));
        var loaded = preparacionService.obtener(id);
        String originalAfter = jdbc.queryForObject("SELECT datos_json_recibidos::text FROM public.solicitud_ficha WHERE id_solicitud=?", String.class, id);
        String preparation = jdbc.queryForObject("SELECT datos_json_preparacion::text FROM public.solicitud_ficha WHERE id_solicitud=?", String.class, id);

        assertEquals("Pendiente", saved.estadoSolicitud());
        assertEquals("Pendiente", loaded.estadoSolicitud());
        assertEquals("Analista DTI", loaded.datosJsonPreparacion().path("usuario").path("cargo").asText());
        assertEquals(mapper.readTree(originalBefore), mapper.readTree(originalAfter));
        assertEquals("Ana", mapper.readTree(originalAfter).path("usuario").path("nombre").asText());
        assertEquals("Analista DTI", mapper.readTree(preparation).path("usuario").path("cargo").asText());
        assertEquals(61, jdbc.queryForObject("SELECT COUNT(*) FROM public.flyway_schema_history WHERE success=TRUE AND version IS NOT NULL", Integer.class));

        var entity = fichaJpaRepository.findById(id).orElseThrow();
        assertEquals("Habilitacion", entity.getTipo());
        assertEquals("Pendiente", entity.getEstado());
        assertTrue(entity.getDatosRecibidos().contains("Ana"));
        assertTrue(entity.getDatosPreparacion().contains("Analista DTI"));
    }

    @Test void stalePreparationRevisionIsRejectedWithoutOverwritingSavedProgress() throws Exception {
        String code = "JPA-REV-" + UUID.randomUUID();
        int id = fichaService.recibir(new RecepcionSolicitudFichaRequest(code, "Deshabilitación",
                mapper.readTree("""
                        {"usuario":{"rut":"12345678-5"}}
                        """))).solicitud().idSolicitud();
        preparacionService.guardar(id, mapper.readTree("""
                {"schemaVersion":2,"revision":0,"nota":"primero"}
                """));

        assertThrows(ResponseStatusException.class, () -> preparacionService.guardar(id,
                mapper.readTree("""
                        {"schemaVersion":2,"revision":0,"nota":"obsoleto"}
                        """)));
        assertEquals("primero", preparacionService.obtener(id).datosJsonPreparacion().path("nota").asText());
    }

    @Test void approvalRepositoryCreatesFuncionarioAndAuditUsingPostgresEnumsAndReturning() throws Exception {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        var audit = tx.execute(status -> {
            String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
            int unitId = jdbc.queryForObject("""
                    INSERT INTO public.unidad_organizacional(nombre_unidad_org,tipo_nivel)
                    VALUES (?, 'Departamento'::public.unidad_tipo_nivel) RETURNING id_unidad_org
                    """, Integer.class, "Unidad JPA " + suffix);
            int actorId = jdbc.queryForObject("""
                    INSERT INTO public.funcionario(id_unidad_org,rut,primer_nombre,primer_apellido,
                        correo_institucional,cargo,vinculo_institucional,estado_operativo,fecha_ingreso)
                    VALUES (?,?, 'Actor','DTI',?,'Personal DTI','CONTRATA','Activo',CURRENT_DATE)
                    RETURNING id_funcionario
                    """, Integer.class, unitId, "1000000-" + Math.floorMod(suffix.hashCode(), 10),
                    "actor-" + suffix + "@example.invalid");
            int requestId = fichaService.recibir(new RecepcionSolicitudFichaRequest("JPA-APP-" + suffix,
                    "Habilitación", mapper.readTree("""
                            {"usuario":{"rut":"12345678-5"}}
                            """)))
                    .solicitud().idSolicitud();
            Integer employeeId = aprobacionRepository.crearFuncionario(new SolicitudAprobacionRepository.FuncionarioNuevo(
                    unitId, null, "12345678-5", "Persona", null, "Nueva", null, null, null,
                    "persona@example.invalid", "Analista", "CONTRATA", java.time.LocalDate.now(), null, null));
            assertNotNull(employeeId);
            return aprobacionRepository.crearAuditoria(requestId, employeeId, actorId, "{\"resultado\":\"ok\"}");
        });
        assertNotNull(audit);
        assertTrue(audit.id() > 0);
        assertNotNull(audit.fecha());
    }
}
