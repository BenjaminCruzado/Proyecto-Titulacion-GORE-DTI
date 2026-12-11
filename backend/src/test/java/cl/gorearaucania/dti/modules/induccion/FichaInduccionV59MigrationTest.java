package cl.gorearaucania.dti.modules.induccion;

import static org.junit.jupiter.api.Assertions.*;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class FichaInduccionV59MigrationTest {
    @Container static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");
    @Container static final PostgreSQLContainer<?> COLLISION_POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");
    static JdbcTemplate jdbc;
    static int firstCategory;
    static int secondCategory;
    static int firstFicha;
    static int secondFicha;
    static int thirdFicha;
    static int creatorId;

    @BeforeAll static void migrateFromV58WithRepresentativeLegacyData() {
        Flyway.configure().dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .target(MigrationVersion.fromVersion("58")).locations("classpath:db/migration").load().migrate();
        jdbc = new JdbcTemplate(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));

        int unit = jdbc.queryForObject("""
                INSERT INTO public.unidad_organizacional(nombre_unidad_org, tipo_nivel)
                VALUES ('Unidad de prueba V59', 'Departamento') RETURNING id_unidad_org
                """, Integer.class);
        creatorId = jdbc.queryForObject("""
                INSERT INTO public.funcionario(
                    id_unidad_org, rut, primer_nombre, primer_apellido, correo_institucional,
                    cargo, vinculo_institucional, estado_operativo, fecha_ingreso
                ) VALUES (?, '99111222-3', 'Prueba', 'Migracion', 'v59@example.invalid',
                    'Practicante', 'PRACTICANTE', 'Activo', CURRENT_DATE)
                RETURNING id_funcionario
                """, Integer.class, unit);
        firstCategory = insertCategory("Correo institucional");
        secondCategory = insertCategory("Herramientas de trabajo");
        firstFicha = insertLegacyFicha(creatorId, "Correo y cuentas", firstCategory);
        secondFicha = insertLegacyFicha(creatorId, "Uso del correo", firstCategory);
        thirdFicha = insertLegacyFicha(creatorId, "Herramientas", secondCategory);

        Flyway.configure().dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration").load().migrate();
    }

    private static int insertCategory(String name) {
        return jdbc.queryForObject("""
                INSERT INTO public.categoria_induccion(nombre_categoria) VALUES (?)
                RETURNING id_categoria_induccion
                """, Integer.class, name);
    }

    private static int insertLegacyFicha(int creator, String title, int category) {
        return jdbc.queryForObject("""
                INSERT INTO public.ficha_induccion(
                    titulo, bajada_resumen, id_categoria_induccion, estado_ficha,
                    id_funcionario_ti_creador
                ) VALUES (?, 'Resumen de prueba V59', ?, 'Publicado', ?)
                RETURNING id_ficha
                """, Integer.class, title, category, creator);
    }

    @Test void migratesEveryExistingFichaCategoryPairBeforeDroppingLegacyColumn() {
        assertEquals(3, jdbc.queryForObject("SELECT count(*) FROM public.ficha_induccion_categoria", Integer.class));
        assertEquals(2, jdbc.queryForObject("SELECT count(*) FROM public.ficha_induccion_categoria WHERE id_categoria_induccion=?", Integer.class, firstCategory));
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM public.ficha_induccion_categoria WHERE id_categoria_induccion=?", Integer.class, secondCategory));
        assertEquals(firstCategory, jdbc.queryForObject("SELECT id_categoria_induccion FROM public.ficha_induccion_categoria WHERE id_ficha=?", Integer.class, firstFicha));
        assertEquals(firstCategory, jdbc.queryForObject("SELECT id_categoria_induccion FROM public.ficha_induccion_categoria WHERE id_ficha=?", Integer.class, secondFicha));
        assertEquals(secondCategory, jdbc.queryForObject("SELECT id_categoria_induccion FROM public.ficha_induccion_categoria WHERE id_ficha=?", Integer.class, thirdFicha));
        assertEquals(3, jdbc.queryForObject("SELECT count(*) FROM public.ficha_induccion WHERE estado_ficha='Publicado' AND bajada_resumen='Resumen de prueba V59'", Integer.class));
        assertFalse(columnExists("id_categoria_induccion"));
    }

    @Test void junctionAllowsUncategorizedFichasAndRejectsDuplicatePairs() {
        int uncategorized = jdbc.queryForObject("""
                INSERT INTO public.ficha_induccion(titulo,bajada_resumen,estado_ficha,id_funcionario_ti_creador)
                VALUES ('Sin categoría', 'Resumen sin categoría', 'Borrador', ?)
                RETURNING id_ficha
                """, Integer.class, creatorId);
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM public.ficha_induccion_categoria WHERE id_ficha=?", Integer.class, uncategorized));
        assertThrows(Exception.class, () -> jdbc.update("""
                INSERT INTO public.ficha_induccion_categoria(id_ficha,id_categoria_induccion) VALUES (?,?)
                """, firstFicha, firstCategory));
        assertThrows(Exception.class, () -> jdbc.update("""
                INSERT INTO public.ficha_induccion_categoria(id_ficha,id_categoria_induccion) VALUES (?,?)
                """, firstFicha, Integer.MAX_VALUE));
    }

    @Test void categoryNamesAreUniqueAfterCaseAndWhitespaceNormalization() {
        assertThrows(Exception.class, () -> insertCategory("  CORREO   INSTITUCIONAL  "));
    }

    @Test void normalizedNameCollisionAbortsMigrationAndKeepsLegacyRelationshipAndColumn() {
        Flyway.configure().dataSource(COLLISION_POSTGRES.getJdbcUrl(), COLLISION_POSTGRES.getUsername(), COLLISION_POSTGRES.getPassword())
                .target(MigrationVersion.fromVersion("58")).locations("classpath:db/migration").load().migrate();
        JdbcTemplate legacy = new JdbcTemplate(new DriverManagerDataSource(
                COLLISION_POSTGRES.getJdbcUrl(), COLLISION_POSTGRES.getUsername(), COLLISION_POSTGRES.getPassword()));
        int unit = legacy.queryForObject("INSERT INTO public.unidad_organizacional(nombre_unidad_org,tipo_nivel) VALUES ('Conflicto V59','Departamento') RETURNING id_unidad_org", Integer.class);
        int actor = legacy.queryForObject("""
                INSERT INTO public.funcionario(id_unidad_org,rut,primer_nombre,primer_apellido,correo_institucional,cargo,vinculo_institucional,estado_operativo,fecha_ingreso)
                VALUES (?,'88776655-4','Test','Collision','collision-v59@example.invalid','Practicante','PRACTICANTE','Activo',CURRENT_DATE)
                RETURNING id_funcionario
                """, Integer.class, unit);
        int one = legacy.queryForObject("INSERT INTO public.categoria_induccion(nombre_categoria) VALUES ('Correo') RETURNING id_categoria_induccion", Integer.class);
        legacy.update("INSERT INTO public.categoria_induccion(nombre_categoria) VALUES (' correo  ')");
        int ficha = legacy.queryForObject("""
                INSERT INTO public.ficha_induccion(titulo,bajada_resumen,id_categoria_induccion,id_funcionario_ti_creador)
                VALUES ('Ficha preservada','Resumen',?,?) RETURNING id_ficha
                """, Integer.class, one, actor);

        Flyway latest = Flyway.configure().dataSource(COLLISION_POSTGRES.getJdbcUrl(), COLLISION_POSTGRES.getUsername(), COLLISION_POSTGRES.getPassword())
                .locations("classpath:db/migration").load();
        assertThrows(FlywayException.class, latest::migrate);

        assertTrue(Boolean.TRUE.equals(legacy.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema='public' AND table_name='ficha_induccion' AND column_name='id_categoria_induccion')
                """, Boolean.class)));
        assertEquals(1, legacy.queryForObject("SELECT id_categoria_induccion FROM public.ficha_induccion WHERE id_ficha=?", Integer.class, ficha));
        assertEquals(0, legacy.queryForObject("""
                SELECT count(*) FROM information_schema.tables WHERE table_schema='public' AND table_name='ficha_induccion_categoria'
                """, Integer.class));
        assertEquals(58, legacy.queryForObject("SELECT max(version::integer) FROM public.flyway_schema_history WHERE success", Integer.class));
    }

    private static boolean columnExists(String name) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM information_schema.columns
                    WHERE table_schema='public' AND table_name='ficha_induccion' AND column_name=?
                )
                """, Boolean.class, name));
    }
}
