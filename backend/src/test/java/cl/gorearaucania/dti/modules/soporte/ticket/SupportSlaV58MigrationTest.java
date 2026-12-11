package cl.gorearaucania.dti.modules.soporte.ticket;

import static org.junit.jupiter.api.Assertions.*;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker=true)
class SupportSlaV58MigrationTest {
    @Container static final PostgreSQLContainer<?> POSTGRES=new PostgreSQLContainer<>("postgres:16-alpine");
    static JdbcTemplate jdbc;
    @BeforeAll static void migrateFromV57WithExistingCustomSla(){
        Flyway.configure().dataSource(POSTGRES.getJdbcUrl(),POSTGRES.getUsername(),POSTGRES.getPassword())
                .target(MigrationVersion.fromVersion("57")).locations("classpath:db/migration").load().migrate();
        jdbc=new JdbcTemplate(new DriverManagerDataSource(POSTGRES.getJdbcUrl(),POSTGRES.getUsername(),POSTGRES.getPassword()));
        jdbc.update("INSERT INTO public.configuracion_sla(prioridad,horas_maximas_resolucion,porcentaje_alerta_medio,porcentaje_alerta_critico) VALUES ('Media',17,55,91)");
        migrate();
    }
    private static void migrate(){Flyway.configure().dataSource(POSTGRES.getJdbcUrl(),POSTGRES.getUsername(),POSTGRES.getPassword()).locations("classpath:db/migration").load().migrate();}
    @Test void preservesExistingPriorityDurationAndLegacyPercentagesWhileSeedingOnlyMissingRows(){
        assertEquals(17,jdbc.queryForObject("SELECT horas_maximas_resolucion FROM public.configuracion_sla WHERE prioridad='Media'",Integer.class));
        assertEquals(55,jdbc.queryForObject("SELECT porcentaje_alerta_medio FROM public.configuracion_sla WHERE prioridad='Media'",Integer.class));
        assertEquals(91,jdbc.queryForObject("SELECT porcentaje_alerta_critico FROM public.configuracion_sla WHERE prioridad='Media'",Integer.class));
        assertEquals(4,jdbc.queryForObject("SELECT count(*) FROM public.configuracion_sla",Integer.class));
        assertEquals(24,jdbc.queryForObject("SELECT horas_maximas_resolucion FROM public.configuracion_sla WHERE prioridad='Baja'",Integer.class));
        assertEquals(8,jdbc.queryForObject("SELECT horas_maximas_resolucion FROM public.configuracion_sla WHERE prioridad='Alta'",Integer.class));
        assertEquals(4,jdbc.queryForObject("SELECT horas_maximas_resolucion FROM public.configuracion_sla WHERE prioridad='Critica'",Integer.class));
        assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM public.configuracion_sla_alertas",Integer.class));
        assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM public.bitacora_configuracion_sla",Integer.class));
    }
    @Test void repeatedFlywayMigrateKeepsOneGlobalConfigAndDoesNotAlterCustomValues(){
        migrate();
        assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM public.configuracion_sla_alertas",Integer.class));
        assertEquals(17,jdbc.queryForObject("SELECT horas_maximas_resolucion FROM public.configuracion_sla WHERE prioridad='Media'",Integer.class));
    }
}
