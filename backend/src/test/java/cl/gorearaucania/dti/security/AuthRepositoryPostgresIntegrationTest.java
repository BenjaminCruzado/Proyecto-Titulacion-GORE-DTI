package cl.gorearaucania.dti.security;

import static org.junit.jupiter.api.Assertions.*;

import cl.gorearaucania.dti.common.persistence.JpaQueryExecutorTestFactory;
import cl.gorearaucania.dti.modules.funcionario.repository.FuncionarioRepository;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class AuthRepositoryPostgresIntegrationTest {
    @Container static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:18.6-alpine");
    static JdbcTemplate jdbc;
    static JpaQueryExecutorTestFactory.Context jpa;
    static int funcionario;
    static AuthRepository repository;

    @BeforeAll static void initializePostgres() {
        Flyway.configure().dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration").load().migrate();
        var source = new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        jdbc = new JdbcTemplate(source);
        jpa = JpaQueryExecutorTestFactory.create(source);
        repository = new AuthRepository(jpa.executor());
        jdbc.update("INSERT INTO public.unidad_organizacional(id_unidad_org,nombre_unidad_org,tipo_nivel) VALUES (10,'Departamento DTI','Departamento') ON CONFLICT (id_unidad_org) DO NOTHING");
        String unique = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        funcionario = jdbc.queryForObject("""
                INSERT INTO public.funcionario(id_unidad_org,rut,primer_nombre,primer_apellido,correo_institucional,cargo,
                    rol_sistema,vinculo_institucional,estado_operativo,fecha_ingreso)
                VALUES (10,?,'Auth','Prueba',?,'Técnico','PersonalDTI','CONTRATA','Activo',CURRENT_DATE) RETURNING id_funcionario
                """, Integer.class, "A" + unique, unique + "@gore.cl");
    }


    @Test void roleServicesDeriveAndPersistCurrentFuncionarioRoleThroughJpa() {
        jdbc.update("UPDATE public.funcionario SET password_hash='encoded',rol_sistema='JefeDTI' WHERE id_funcionario=?", funcionario);
        var entityManager = org.springframework.orm.jpa.SharedEntityManagerCreator.createSharedEntityManager(jpa.factory().getObject());

        var funcionarios = new JpaRepositoryFactory(entityManager).getRepository(FuncionarioRepository.class);
        var tx = new org.springframework.transaction.support.TransactionTemplate(jpa.transactionManager());
        var userDetails = tx.execute(status -> new FuncionarioUserDetailsService(funcionarios)
                    .loadUserByUsername(jdbc.queryForObject("SELECT correo_institucional FROM public.funcionario WHERE id_funcionario=?", String.class, funcionario)));
        assertInstanceOf(FuncionarioPrincipal.class, userDetails);
        assertEquals("JefeDTI", ((FuncionarioPrincipal) userDetails).rol());
        jdbc.update("UPDATE public.funcionario SET rol_sistema='Practicante',vinculo_institucional='CONTRATA' WHERE id_funcionario=?", funcionario);
        var current = tx.execute(status -> new CurrentFuncionarioRoleService(funcionarios).refresh(funcionario).orElseThrow());
        assertEquals("PersonalDTI", current.role());
        assertEquals("PersonalDTI", jdbc.queryForObject("SELECT rol_sistema::text FROM public.funcionario WHERE id_funcionario=?", String.class, funcionario));

    }
    @AfterAll static void closeJpa() { if (jpa != null) jpa.close(); }

    @Test void verificationCodeLifecycleAndInitialPasswordUsePostgresTransactions() {
        String email = jdbc.queryForObject("SELECT correo_institucional FROM public.funcionario WHERE id_funcionario=?", String.class, funcionario);
        assertNotNull(repository.eligible(email.toUpperCase()));
        var tx = new org.springframework.transaction.support.TransactionTemplate(jpa.transactionManager());
        tx.executeWithoutResult(status -> {
            repository.crearCodigo(funcionario, "hmac-value", OffsetDateTime.now().plusMinutes(5));
            var verification = repository.latestCode(funcionario);
        assertNotNull(verification);
        assertEquals("hmac-value", verification.hash());
            repository.incrementAttempts(verification.id());
            repository.consume(verification.id());
        assertNotNull(repository.latestCode(funcionario).usedAt());
            repository.invalidarCodigos(funcionario);
        });
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM public.funcionario_codigo_verificacion WHERE id_funcionario=? AND usado_en IS NULL AND invalidado_en IS NULL", Integer.class, funcionario));
        assertTrue(repository.setInitialPassword(funcionario, "bcrypt-hash"));
        assertFalse(repository.setInitialPassword(funcionario, "other-hash"));
        assertEquals("bcrypt-hash", jdbc.queryForObject("SELECT password_hash FROM public.funcionario WHERE id_funcionario=?", String.class, funcionario));
        assertEquals("PersonalDTI", jdbc.queryForObject("SELECT rol_sistema::text FROM public.funcionario WHERE id_funcionario=?", String.class, funcionario));
    }
}
