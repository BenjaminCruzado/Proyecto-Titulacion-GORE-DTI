package cl.gorearaucania.dti.modules.solicitud;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import cl.gorearaucania.dti.modules.solicitud.dto.RecepcionSolicitudFichaRequest;
import cl.gorearaucania.dti.modules.solicitud.repository.SolicitudAprobacionRepository;
import cl.gorearaucania.dti.modules.solicitud.repository.SolicitudFichaRepository;
import cl.gorearaucania.dti.modules.solicitud.repository.SolicitudFichaJpaRepository;
import cl.gorearaucania.dti.modules.solicitud.repository.SolicitudJpaQuery;
import cl.gorearaucania.dti.modules.solicitud.service.SolicitudAprobacionService;
import cl.gorearaucania.dti.modules.solicitud.service.SolicitudFichaService;
import cl.gorearaucania.dti.modules.solicitud.service.SolicitudPreparacionService;
import cl.gorearaucania.dti.security.FuncionarioPrincipal;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import tools.jackson.databind.ObjectMapper;

@Testcontainers(disabledWithoutDocker = true)
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({SolicitudJpaQuery.class, SolicitudFichaRepository.class, SolicitudAprobacionRepository.class,
        SolicitudFichaService.class, SolicitudPreparacionService.class, SolicitudAprobacionService.class,
        SolicitudAprobacionPostgresIntegrationTest.JsonConfig.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class SolicitudAprobacionPostgresIntegrationTest {
    @TestConfiguration static class JsonConfig {
        @Bean ObjectMapper objectMapper() { return new ObjectMapper(); }
    }

    @Container static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired JdbcTemplate jdbc;
    @Autowired SolicitudFichaService fichaService;
    @Autowired SolicitudPreparacionService preparacionService;
    @Autowired SolicitudAprobacionService aprobacionService;
    @Autowired PlatformTransactionManager transactionManager;
    @Autowired ObjectMapper mapper;
    @MockitoSpyBean SolicitudAprobacionRepository aprobacionRepository;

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

    @AfterEach void clearSecurityContext() { SecurityContextHolder.clearContext(); }

    @Test void approvesRequestAndPersistsEmployeeAccessGroupAuditAndResponsibleActor() throws Exception {
        ApprovalFixture f = createFixture();
        try {
            setActor(f.actorId());
            var response = aprobacionService.aprobar(f.requestId());

            assertEquals("Procesada", response.estadoSolicitud());
            assertEquals(1, count("SELECT COUNT(*) FROM public.solicitud_ficha WHERE id_solicitud=? AND estado_solicitud='Procesada'::public.solicitud_ficha_estado", f.requestId()));
            Integer employeeId = jdbc.queryForObject("SELECT id_funcionario FROM public.funcionario WHERE rut=?", Integer.class, f.rut());
            assertEquals(response.idFuncionario(), employeeId);
            assertEquals(1, count("SELECT COUNT(*) FROM public.acceso_funcionario WHERE id_funcionario=? AND id_sistema=? AND estado_acceso='Habilitado'::public.acceso_estado AND id_funcionario_ti_registro=?", employeeId, f.systemId(), f.actorId()));
            assertEquals(1, count("SELECT COUNT(*) FROM public.funcionario_grupo_correo WHERE id_funcionario=? AND id_grupo_correo=? AND estado='Habilitado'::public.acceso_estado", employeeId, f.groupId()));
            assertEquals(1, count("SELECT COUNT(*) FROM public.auditoria_ficha WHERE id_solicitud=? AND id_funcionario=? AND id_funcionario_ti_registro=? AND accion_realizada='Aprobacion_Habilitacion'::public.auditoria_ficha_accion", f.requestId(), employeeId, f.actorId()));
            assertNotNull(response.idAuditoria());
            assertEquals(f.actorId(), jdbc.queryForObject("SELECT id_funcionario_ti_registro FROM public.auditoria_ficha WHERE id_auditoria=?", Integer.class, response.idAuditoria()));
        } finally { deleteFixture(f); }
    }

    @Test void failureAfterCreatingEmployeeRollsBackApprovalWrites() throws Exception {
        ApprovalFixture f = createFixture();
        try {
            setActor(f.actorId());
            doAnswer(invocation -> {
                invocation.callRealMethod();
                throw new DataAccessResourceFailureException("injected after employee insert");
            }).when(aprobacionRepository).crearFuncionario(any());

            assertThrows(DataAccessResourceFailureException.class, () -> aprobacionService.aprobar(f.requestId()));

            assertApprovalRolledBack(f);
        } finally { deleteFixture(f); }
    }

    @Test void failureAfterInsertingAccessRollsBackEmployeeAccessGroupAuditAndRequest() throws Exception {
        ApprovalFixture f = createFixture();
        try {
            setActor(f.actorId());
            doAnswer(invocation -> {
                invocation.callRealMethod();
                throw new DataAccessResourceFailureException("injected after access insert");
            }).when(aprobacionRepository).crearAcceso(anyInt(), anyInt(), any(), any(), any());

            assertThrows(DataAccessResourceFailureException.class, () -> aprobacionService.aprobar(f.requestId()));

            assertApprovalRolledBack(f);
            assertEquals(0, count("SELECT COUNT(*) FROM public.funcionario_grupo_correo WHERE id_grupo_correo=?", f.groupId()));
        } finally { deleteFixture(f); }
    }

    @Test void concurrentApprovalsOfSameRequestProduceOnlyOneApproval() throws Exception {
        ApprovalFixture f = createFixture();
        ExecutorService workers = Executors.newFixedThreadPool(2);
        CountDownLatch firstEmployeeCreated = new CountDownLatch(1);
        CountDownLatch releaseFirst = new CountDownLatch(1);
        CountDownLatch secondTransactionStarted = new CountDownLatch(1);
        AtomicInteger secondPid = new AtomicInteger();
        AtomicBoolean pauseOnce = new AtomicBoolean(true);
        try {
            doAnswer(invocation -> {
                Object result = invocation.callRealMethod();
                if (pauseOnce.compareAndSet(true, false)) {
                    firstEmployeeCreated.countDown();
                    await(releaseFirst);
                }
                return result;
            }).when(aprobacionRepository).crearFuncionario(any());

            Future<?> first = workers.submit(() -> approveInOwnTransaction(f, null, null));
            assertTrue(firstEmployeeCreated.await(10, TimeUnit.SECONDS), "First approval inserted its employee");
            Future<?> second = workers.submit(() -> approveInOwnTransaction(f, secondPid, secondTransactionStarted));
            assertTrue(secondTransactionStarted.await(10, TimeUnit.SECONDS), "Second transaction started");
            awaitDatabaseLock(secondPid.get());
            releaseFirst.countDown();

            assertNotNull(first.get(20, TimeUnit.SECONDS));
            ExecutionException conflict = assertThrows(ExecutionException.class, () -> second.get(20, TimeUnit.SECONDS));
            assertInstanceOf(ResponseStatusException.class, conflict.getCause());
            assertEquals(HttpStatus.CONFLICT, ((ResponseStatusException) conflict.getCause()).getStatusCode());
            assertEquals(1, count("SELECT COUNT(*) FROM public.funcionario WHERE rut=?", f.rut()));
            int employeeId = jdbc.queryForObject("SELECT id_funcionario FROM public.funcionario WHERE rut=?", Integer.class, f.rut());
            assertEquals(1, count("SELECT COUNT(*) FROM public.acceso_funcionario WHERE id_funcionario=? AND id_sistema=?", employeeId, f.systemId()));
            assertEquals(1, count("SELECT COUNT(*) FROM public.funcionario_grupo_correo WHERE id_funcionario=? AND id_grupo_correo=?", employeeId, f.groupId()));
            assertEquals(1, count("SELECT COUNT(*) FROM public.auditoria_ficha WHERE id_solicitud=?", f.requestId()));
            assertEquals("Procesada", requestState(f.requestId()));
        } finally {
            releaseFirst.countDown();
            workers.shutdownNow();
            workers.awaitTermination(5, TimeUnit.SECONDS);
            deleteFixture(f);
        }
    }

    private Object approveInOwnTransaction(ApprovalFixture f, AtomicInteger pid, CountDownLatch started) {
        setActor(f.actorId());
        try {
            return new TransactionTemplate(transactionManager).execute(status -> {
                if (pid != null) pid.set(jdbc.queryForObject("SELECT pg_backend_pid()", Integer.class));
                if (started != null) started.countDown();
                return aprobacionService.aprobar(f.requestId());
            });
        } finally { SecurityContextHolder.clearContext(); }
    }

    private void assertApprovalRolledBack(ApprovalFixture f) {
        assertEquals("Pendiente", requestState(f.requestId()));
        assertEquals(0, count("SELECT COUNT(*) FROM public.funcionario WHERE rut=?", f.rut()));
        assertEquals(0, count("SELECT COUNT(*) FROM public.acceso_funcionario WHERE id_sistema=? AND id_funcionario_ti_registro=?", f.systemId(), f.actorId()));
        assertEquals(0, count("SELECT COUNT(*) FROM public.funcionario_grupo_correo WHERE id_grupo_correo=?", f.groupId()));
        assertEquals(0, count("SELECT COUNT(*) FROM public.auditoria_ficha WHERE id_solicitud=?", f.requestId()));
    }

    private ApprovalFixture createFixture() throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        int body = 10_000_000 + Math.floorMod(suffix.hashCode(), 89_999_999);
        String rut = body + "-" + rutDv(body);
        int actorBody = 900_000 + Math.floorMod((suffix + "actor").hashCode(), 8_999_999);
        String actorRut = actorBody + "-" + rutDv(actorBody);
        int unit = jdbc.queryForObject("INSERT INTO public.unidad_organizacional(nombre_unidad_org,tipo_nivel) VALUES (?, 'Departamento'::public.unidad_tipo_nivel) RETURNING id_unidad_org", Integer.class, "IT aprobación " + suffix);
        int actor = jdbc.queryForObject("""
                INSERT INTO public.funcionario(id_unidad_org,rut,primer_nombre,primer_apellido,correo_institucional,
                    cargo,rol_sistema,vinculo_institucional,estado_operativo,fecha_ingreso)
                VALUES (?,?,'Actor','DTI',?,'Personal DTI','PersonalDTI'::public.funcionario_rol_sistema,
                    'CONTRATA'::public.funcionario_vinculo,'Activo'::public.funcionario_estado_operativo,CURRENT_DATE)
                RETURNING id_funcionario
                """, Integer.class, unit, actorRut, "actor-" + suffix + "@example.test");
        int system = jdbc.queryForObject("""
                INSERT INTO public.sistema_institucional(codigo_catalogo,grupo,nombre_sistema,estado)
                VALUES (?, 'Accesos generales', ?, 'Activo'::public.sistema_estado) RETURNING id_sistema
                """, Integer.class, "IT-" + suffix, "Sistema de prueba " + suffix);
        String groupEmail = "grupo-" + suffix + "@example.test";
        int group = jdbc.queryForObject("INSERT INTO public.grupo_correo(nombre,correo) VALUES (?,?) RETURNING id_grupo_correo",
                Integer.class, "Grupo de prueba " + suffix, groupEmail);

        var received = fichaService.recibir(new RecepcionSolicitudFichaRequest("IT-APR-" + suffix, "Habilitación", mapper.readTree("""
                {"accesos":[],"intranets":[],"carpetas":[],"plataformas":[],"gruposCorreo":[],"methasysSolicitado":false}
                """)));
        int request = received.solicitud().idSolicitud();
        String preparation = mapper.writeValueAsString(java.util.Map.of(
                "schemaVersion", 2, "revision", 0,
                "usuario", java.util.Map.of("rut", rut, "primerNombre", "Persona", "primerApellido", "Prueba",
                        "correoInstitucional", "persona-" + suffix + "@example.test", "cargo", "Analista",
                        "calidadJuridica", "CONTRATA", "idUnidadOrg", unit),
                "accesosDirectos", java.util.List.of(java.util.Map.of("fuente", "accesos", "codigo", "IT-" + suffix,
                        "idSistema", system, "decision", "HABILITAR")),
                "gruposCorreoDirectos", java.util.List.of(java.util.Map.of("idGrupoCorreo", group,
                        "correo", groupEmail, "decision", "HABILITAR"))));
        preparacionService.guardar(request, mapper.readTree(preparation));
        return new ApprovalFixture(unit, actor, system, group, request, rut, actorRut);
    }

    private void deleteFixture(ApprovalFixture f) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            jdbc.update("DELETE FROM public.auditoria_ficha WHERE id_solicitud=?", f.requestId());
            Integer employee = jdbc.query("SELECT id_funcionario FROM public.funcionario WHERE rut=?", rs -> rs.next() ? rs.getInt(1) : null, f.rut());
            if (employee != null) {
                jdbc.update("DELETE FROM public.acceso_funcionario WHERE id_funcionario=?", employee);
                jdbc.update("DELETE FROM public.funcionario_grupo_correo WHERE id_funcionario=?", employee);
                jdbc.update("DELETE FROM public.funcionario WHERE id_funcionario=?", employee);
            }
            jdbc.update("DELETE FROM public.solicitud_ficha WHERE id_solicitud=?", f.requestId());
            jdbc.update("DELETE FROM public.grupo_correo WHERE id_grupo_correo=?", f.groupId());
            jdbc.update("DELETE FROM public.sistema_institucional WHERE id_sistema=?", f.systemId());
            jdbc.update("DELETE FROM public.funcionario WHERE id_funcionario=?", f.actorId());
            jdbc.update("DELETE FROM public.unidad_organizacional WHERE id_unidad_org=?", f.unitId());
        });
    }

    private int count(String sql, Object... params) { return jdbc.queryForObject(sql, Integer.class, params); }
    private String requestState(int id) { return jdbc.queryForObject("SELECT estado_solicitud::text FROM public.solicitud_ficha WHERE id_solicitud=?", String.class, id); }
    private static void setActor(int id) {
        var principal = new FuncionarioPrincipal(id, "actor@example.test", "Actor DTI", "PersonalDTI", "test");
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities()));
        SecurityContextHolder.setContext(context);
    }
    private void awaitDatabaseLock(int pid) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(8);
        while (System.nanoTime() < deadline) {
            Boolean blocked = jdbc.queryForObject("SELECT cardinality(pg_blocking_pids(?)) > 0", Boolean.class, pid);
            if (Boolean.TRUE.equals(blocked)) return;
            Thread.sleep(25);
        }
        fail("The second approval transaction did not wait on a PostgreSQL row lock.");
    }
    private static void await(CountDownLatch latch) {
        try { if (!latch.await(15, TimeUnit.SECONDS)) throw new IllegalStateException("Timed out waiting for test coordination"); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IllegalStateException(e); }
    }
    private static String rutDv(int body) {
        int sum = 0, factor = 2;
        for (int i = Integer.toString(body).length() - 1; i >= 0; i--) {
            sum += Character.digit(Integer.toString(body).charAt(i), 10) * factor;
            factor = factor == 7 ? 2 : factor + 1;
        }
        int dv = 11 - sum % 11;
        return dv == 11 ? "0" : dv == 10 ? "K" : Integer.toString(dv);
    }
    private record ApprovalFixture(int unitId, int actorId, int systemId, int groupId, int requestId,
                                   String rut, String actorRut) {}
}
