package cl.gorearaucania.dti.modules.funcionario.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import cl.gorearaucania.dti.modules.funcionario.controller.FuncionarioController;
import cl.gorearaucania.dti.modules.funcionario.dto.FuncionarioResumenDto;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({FuncionarioService.class, FuncionarioController.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class FuncionarioEstadoGrupoPostgresIntegrationTest {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:18.6-alpine");

    @Autowired JdbcTemplate jdbc;
    @Autowired FuncionarioController controller;

    private String suffix;
    private int unidadPrincipal;
    private int unidadSecundaria;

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
    void createFixtures() {
        suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        unidadPrincipal = insertUnit("Filtro principal " + suffix);
        unidadSecundaria = insertUnit("Filtro secundaria " + suffix);
        insertFuncionario(unidadPrincipal, "Activo", "Principal");
        insertFuncionario(unidadPrincipal, "Pendiente", "Pendiente");
        insertFuncionario(unidadPrincipal, "Desactivado", "Desactivado");
        insertFuncionario(unidadSecundaria, "Desactivado", "FueraUnidad");
    }

    @Test
    void activosEInactivosFiltranEstadosDelEnumYConservanTextoYUnidad() {
        String query = "Filtro" + suffix;

        var activos = controller.buscar(query, unidadPrincipal, 0, 20, null, "ACTIVOS");
        var inactivos = controller.buscar(query, unidadPrincipal, 0, 20, null, "INACTIVOS");

        assertEquals(1, activos.totalElementos());
        assertEquals(java.util.List.of("Activo"), estados(activos.contenido()));
        assertEquals(2, inactivos.totalElementos());
        assertEquals(java.util.Set.of("Pendiente", "Desactivado"),
                new java.util.HashSet<>(estados(inactivos.contenido())));

        var inactivosOtraUnidad = controller.buscar(query, unidadSecundaria, 0, 20, null, "INACTIVOS");
        assertEquals(1, inactivosOtraUnidad.totalElementos());
        assertEquals(java.util.List.of("Desactivado"), estados(inactivosOtraUnidad.contenido()));

        var activosPorTexto = controller.buscar("Principal", unidadPrincipal, 0, 20, null, "ACTIVOS");
        assertEquals(1, activosPorTexto.totalElementos());
        assertEquals(java.util.List.of("Activo"), estados(activosPorTexto.contenido()));
    }

    private int insertUnit(String name) {
        return jdbc.queryForObject("""
                INSERT INTO public.unidad_organizacional(nombre_unidad_org, tipo_nivel)
                VALUES (?, 'Departamento') RETURNING id_unidad_org
                """, Integer.class, name);
    }

    private void insertFuncionario(int unidadId, String estado, String tag) {
        String name = "Filtro" + suffix + tag;
        jdbc.update("""
                INSERT INTO public.funcionario(
                    id_unidad_org, rut, primer_nombre, primer_apellido, correo_institucional,
                    cargo, rol_sistema, vinculo_institucional, estado_operativo, fecha_ingreso)
                VALUES (?, ?, ?, ?, ?, 'Analista de prueba', 'PersonalDTI', 'CONTRATA',
                    CAST(? AS public.funcionario_estado_operativo), CURRENT_DATE)
                """, unidadId, validRut(tag + suffix), name, "Prueba" + suffix,
                tag.toLowerCase() + "-" + suffix + "@example.invalid", estado);
    }

    private static java.util.List<String> estados(java.util.List<FuncionarioResumenDto> funcionarios) {
        return funcionarios.stream().map(FuncionarioResumenDto::estadoOperativo).toList();
    }

    private static String validRut(String seed) {
        String digits = String.format("%08d", Math.abs(seed.hashCode()) % 100_000_000);
        int sum = 0;
        int multiplier = 2;
        for (int i = digits.length() - 1; i >= 0; i--) {
            sum += (digits.charAt(i) - '0') * multiplier;
            multiplier = multiplier == 7 ? 2 : multiplier + 1;
        }
        int value = 11 - sum % 11;
        char check = value == 11 ? '0' : value == 10 ? 'K' : (char) ('0' + value);
        return digits + check;
    }
}
