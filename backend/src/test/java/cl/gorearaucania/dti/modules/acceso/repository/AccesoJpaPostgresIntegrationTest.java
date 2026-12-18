package cl.gorearaucania.dti.modules.acceso.repository;

import static org.junit.jupiter.api.Assertions.*;

import cl.gorearaucania.dti.common.persistence.JpaQueryExecutorTestFactory;
import cl.gorearaucania.dti.modules.acceso.service.AccesoService;
import cl.gorearaucania.dti.modules.acceso.dto.AccesoDtos.ActualizarAccesosRequest;
import cl.gorearaucania.dti.modules.acceso.dto.AccesoDtos.CambioSolicitadoDto;
import cl.gorearaucania.dti.security.FuncionarioPrincipal;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class AccesoJpaPostgresIntegrationTest {
    @Container static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:18.6-alpine");
    static JdbcTemplate jdbc;
    static JpaQueryExecutorTestFactory.Context jpa;
    static TransactionTemplate tx;
    static int funcionario;
    static int sistema;
    static int grupoCorreo;

    @BeforeAll static void initializePostgres() {
        Flyway.configure().dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration").load().migrate();
        var source = new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        jdbc = new JdbcTemplate(source);
        jpa = JpaQueryExecutorTestFactory.create(source);
        tx = new TransactionTemplate(jpa.transactionManager());
        jdbc.update("INSERT INTO public.unidad_organizacional(id_unidad_org,nombre_unidad_org,tipo_nivel) VALUES (10,'Departamento DTI','Departamento') ON CONFLICT (id_unidad_org) DO NOTHING");
        String unique = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        funcionario = jdbc.queryForObject("""
                INSERT INTO public.funcionario(id_unidad_org,rut,primer_nombre,primer_apellido,correo_institucional,cargo,
                    rol_sistema,vinculo_institucional,estado_operativo,fecha_ingreso)
                VALUES (10,?,'Acceso','Prueba',?,'Técnico','PersonalDTI','CONTRATA','Activo',CURRENT_DATE) RETURNING id_funcionario
                """, Integer.class, "A" + unique, unique + "@gore.cl");
        sistema = jdbc.queryForObject("""
                INSERT INTO public.sistema_institucional(codigo_catalogo,grupo,nombre_sistema,descripcion,estado)
                VALUES (?,'Accesos generales',?,'Sistema de prueba','Activo') RETURNING id_sistema
                """, Integer.class, "TST-" + unique, "Sistema test " + unique);
        grupoCorreo = jdbc.queryForObject("INSERT INTO public.grupo_correo(nombre,correo) VALUES ('Grupo test',?) RETURNING id_grupo_correo",
                Integer.class, unique + "@example.org");
    }

    @AfterAll static void closeJpa() { if (jpa != null) jpa.close(); }

    @Test void nativeCatalogAccessAndGroupRepositoriesPreserveFilteringAndNormalization() {
        var systems = new SistemaCatalogoRepository(jpa.executor()).buscarPorCodigos(java.util.List.of(
                jdbc.queryForObject("SELECT codigo_catalogo FROM public.sistema_institucional WHERE id_sistema=?", String.class, sistema)));
        assertEquals(1, systems.size());
        assertEquals(sistema, systems.getFirst().idSistema());
        assertNotNull(new SistemaCatalogoRepository(jpa.executor()).listarMethasys());
        var groups = new GrupoCorreoCatalogoRepository(jpa.executor()).buscarPorCorreosExactos(
                java.util.List.of(jdbc.queryForObject("SELECT correo FROM public.grupo_correo WHERE id_grupo_correo=?", String.class, grupoCorreo).toUpperCase()));
        assertEquals(grupoCorreo, groups.getFirst().idGrupoCorreo());
        assertEquals(0, new AccesoRepository(jpa.executor()).listarGruposCorreo(funcionario, false).size());
        assertEquals(1, new AccesoRepository(jpa.executor()).listarGruposCorreo(funcionario, true).stream()
                .filter(group -> group.idGrupoCorreo().equals(grupoCorreo)).count());
    }

    @Test void accessChangesAndAuditCommitAtomicallyAndAuditFailureRollsBack() {
        var principal = new FuncionarioPrincipal(funcionario, "test@gore.cl", "Acceso Prueba", "PersonalDTI", "hash");
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
        var service = new AccesoService(new AccesoRepository(jpa.executor()));
        try {
            var result = tx.execute(status -> service.actualizar(funcionario, new ActualizarAccesosRequest(
                    java.util.List.of(new CambioSolicitadoDto(sistema, "Deshabilitado", "Habilitado")))));
            assertNotNull(result.idAuditoria());
            assertNotNull(result.fecha());
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM public.acceso_funcionario WHERE id_funcionario=? AND id_sistema=? AND estado_acceso='Habilitado'", Integer.class, funcionario, sistema));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM public.auditoria_ficha WHERE id_funcionario=? AND accion_realizada='Edicion_Directa' AND resumen_cambios->>'tipo'='ActualizacionAccesos'", Integer.class, funcionario));

            jdbc.execute("CREATE FUNCTION public.fail_access_audit() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'forced access audit failure'; END $$");
            jdbc.execute("CREATE TRIGGER test_fail_access_audit BEFORE INSERT ON public.auditoria_ficha FOR EACH ROW EXECUTE FUNCTION public.fail_access_audit()");
            try {
                var exception = assertThrows(RuntimeException.class, () -> tx.executeWithoutResult(status ->
                        service.actualizar(funcionario, new ActualizarAccesosRequest(
                                java.util.List.of(new CambioSolicitadoDto(sistema, "Habilitado", "Deshabilitado"))))));
                assertNotNull(exception);
                assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM public.acceso_funcionario WHERE id_funcionario=? AND id_sistema=? AND estado_acceso='Habilitado'", Integer.class, funcionario, sistema));
                assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM public.auditoria_ficha WHERE id_funcionario=? AND accion_realizada='Edicion_Directa' AND resumen_cambios->>'tipo'='ActualizacionAccesos'", Integer.class, funcionario));
            } finally {
                jdbc.execute("DROP TRIGGER test_fail_access_audit ON public.auditoria_ficha");
                jdbc.execute("DROP FUNCTION public.fail_access_audit()");
            }
        } finally { SecurityContextHolder.clearContext(); }
    }

    @Test void folderPermissionUpdatesRequireMatchingOwnerAndPreviousValues() {
        var repository = new AccesoRepository(jpa.executor());
        Integer ownerFuncionario = insertFuncionario("Owner");
        Integer anotherFuncionario = insertFuncionario("Other");
        String folderSystemKey = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        Integer folderSystem = jdbc.queryForObject("""
                INSERT INTO public.sistema_institucional(codigo_catalogo,grupo,nombre_sistema,descripcion,estado)
                VALUES (?,'Carpetas compartidas en Drive',?,'Sistema de prueba','Activo')
                RETURNING id_sistema
                """, Integer.class, "FOLDER-" + folderSystemKey, "Carpeta de prueba " + folderSystemKey);
        Integer accessId = repository.crearCarpetaCompartida(ownerFuncionario, folderSystem, funcionario, "LECTURA");
        assertNotNull(accessId);
        jdbc.update("UPDATE public.acceso_funcionario SET observaciones='conservar observación' WHERE id_acceso=?", accessId);
        var listedAccess = repository.listarSistemas(ownerFuncionario, true).stream()
                .filter(row -> row.idSistema().equals(folderSystem)).findFirst().orElseThrow();
        assertEquals(accessId, listedAccess.idAcceso());
        assertEquals("LECTURA", listedAccess.permisoCarpeta());
        assertTrue(listedAccess.esCarpetaCompartida());

        assertEquals(0, repository.actualizarPermisoCarpeta(anotherFuncionario, accessId,
                "LECTURA", "LECTURA Y ESCRITURA"));
        assertEquals(0, repository.actualizarPermisoCarpeta(ownerFuncionario, Integer.MAX_VALUE,
                "LECTURA", "LECTURA Y ESCRITURA"));
        assertEquals(0, repository.actualizarPermisoCarpeta(ownerFuncionario, accessId,
                "LECTURA Y ESCRITURA", "LECTURA"));
        assertFolderAccess(accessId, "Habilitado", "LECTURA");

        assertEquals(1, repository.actualizarPermisoCarpeta(ownerFuncionario, accessId,
                "LECTURA", "LECTURA Y ESCRITURA"));
        assertFolderAccess(accessId, "Habilitado", "LECTURA Y ESCRITURA");
        assertEquals("conservar observación", jdbc.queryForObject(
                "SELECT observaciones FROM public.acceso_funcionario WHERE id_acceso=?", String.class, accessId));

        assertEquals(0, repository.actualizarEstadoPermisoCarpeta(anotherFuncionario, accessId, funcionario,
                "Habilitado", "Deshabilitado", "LECTURA Y ESCRITURA", null));
        assertEquals(0, repository.actualizarEstadoPermisoCarpeta(ownerFuncionario, Integer.MAX_VALUE, funcionario,
                "Habilitado", "Deshabilitado", "LECTURA Y ESCRITURA", null));
        assertEquals(0, repository.actualizarEstadoPermisoCarpeta(ownerFuncionario, accessId, funcionario,
                "Deshabilitado", "Deshabilitado", "LECTURA Y ESCRITURA", null));
        assertEquals(0, repository.actualizarEstadoPermisoCarpeta(ownerFuncionario, accessId, funcionario,
                "Habilitado", "Deshabilitado", "LECTURA", null));
        assertFolderAccess(accessId, "Habilitado", "LECTURA Y ESCRITURA");

        assertEquals(1, repository.actualizarEstadoPermisoCarpeta(ownerFuncionario, accessId, funcionario,
                "Habilitado", "Deshabilitado", "LECTURA Y ESCRITURA", null));
        assertFolderAccess(accessId, "Deshabilitado", null);
        assertEquals(0, repository.actualizarPermisoCarpeta(ownerFuncionario, accessId,
                "LECTURA Y ESCRITURA", "LECTURA"));
        assertFolderAccess(accessId, "Deshabilitado", null);
    }

    private int insertFuncionario(String firstName) {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        return jdbc.queryForObject("""
                INSERT INTO public.funcionario(id_unidad_org,rut,primer_nombre,primer_apellido,correo_institucional,cargo,
                    rol_sistema,vinculo_institucional,estado_operativo,fecha_ingreso)
                VALUES (10,?,?,'Funcionario',?,'Técnico','PersonalDTI','CONTRATA','Activo',CURRENT_DATE)
                RETURNING id_funcionario
                """, Integer.class, firstName.substring(0, 1) + suffix, firstName,
                suffix + "@gore.cl");
    }

    private void assertFolderAccess(int accessId, String expectedState, String expectedPermission) {
        assertEquals(expectedState, jdbc.queryForObject(
                "SELECT estado_acceso::text FROM public.acceso_funcionario WHERE id_acceso=?", String.class, accessId));
        assertEquals(expectedPermission, jdbc.queryForObject(
                "SELECT permiso_carpeta::text FROM public.acceso_funcionario WHERE id_acceso=?", String.class, accessId));
    }
}
