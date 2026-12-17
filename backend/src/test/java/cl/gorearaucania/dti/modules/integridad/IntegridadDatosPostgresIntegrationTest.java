package cl.gorearaucania.dti.modules.integridad;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.sql.SQLException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class IntegridadDatosPostgresIntegrationTest {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactionManager;

    TransactionTemplate transaction;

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

    @BeforeEach
    void configureTransactionTemplate() {
        transaction = new TransactionTemplate(transactionManager);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Test
    void rejectsDuplicatePrimaryKey() {
        int id = 2_000_000_001;
        transaction.executeWithoutResult(status -> jdbc.update("""
                INSERT INTO public.unidad_organizacional
                    (id_unidad_org, nombre_unidad_org, tipo_nivel)
                VALUES (?, 'RNF07 clave primaria', 'Departamento')
                """, id));

        DataIntegrityViolationException exception = assertThrows(DataIntegrityViolationException.class, () -> transaction.executeWithoutResult(status ->
                jdbc.update("""
                        INSERT INTO public.unidad_organizacional
                            (id_unidad_org, nombre_unidad_org, tipo_nivel)
                        VALUES (?, 'RNF07 clave primaria duplicada', 'Departamento')
                        """, id)));
        assertEquals("23505", assertInstanceOf(SQLException.class, rootCause(exception)).getSQLState());
    }

    @Test
    void rejectsForeignKeyToMissingOrganizationalUnit() {
        DataIntegrityViolationException exception = assertThrows(DataIntegrityViolationException.class, () -> transaction.executeWithoutResult(status ->
                jdbc.update("""
                        INSERT INTO public.funcionario (
                            id_unidad_org, rut, primer_nombre, primer_apellido,
                            correo_institucional, cargo, vinculo_institucional,
                            estado_operativo, fecha_ingreso
                        ) VALUES (?, '99999999-1', 'RNF07', 'Integridad',
                                  'rnf07-integridad@example.invalid', 'Prueba',
                                  'PLANTA', 'Activo', CURRENT_DATE)
                        """, Integer.MAX_VALUE)));
        assertEquals("23503", assertInstanceOf(SQLException.class, rootCause(exception)).getSQLState());
    }

    @Test
    void retrievesRecordWithPersistedValuesAfterCommit() {
        String name = "Unidad prueba RNF07 persistencia";
        Integer id = transaction.execute(status -> jdbc.queryForObject("""
                INSERT INTO public.unidad_organizacional (nombre_unidad_org, tipo_nivel)
                VALUES (?, 'Departamento')
                RETURNING id_unidad_org
                """, Integer.class, name));

        assertEquals(name, transaction.execute(status -> jdbc.queryForObject(
                "SELECT nombre_unidad_org FROM public.unidad_organizacional WHERE id_unidad_org = ?",
                String.class, id)));
        assertEquals("Departamento", transaction.execute(status -> jdbc.queryForObject(
                "SELECT tipo_nivel::text FROM public.unidad_organizacional WHERE id_unidad_org = ?",
                String.class, id)));
    }

    private static Throwable rootCause(Throwable error) {
        Throwable cause = error;
        while (cause.getCause() != null && cause.getCause() != cause) {
            cause = cause.getCause();
        }
        return cause;
    }
}
