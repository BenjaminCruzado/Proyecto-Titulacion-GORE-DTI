package cl.gorearaucania.dti.modules.induccion;

import static org.junit.jupiter.api.Assertions.*;

import cl.gorearaucania.dti.modules.induccion.dto.InduccionDtos.CategoriaDto;
import cl.gorearaucania.dti.modules.induccion.dto.InduccionDtos.CrearFichaRequest;
import cl.gorearaucania.dti.modules.induccion.dto.InduccionDtos.EditarFichaRequest;
import cl.gorearaucania.dti.modules.induccion.controller.InduccionController;
import cl.gorearaucania.dti.modules.induccion.repository.InduccionRepositoryImpl;
import cl.gorearaucania.dti.modules.induccion.service.InduccionService;
import cl.gorearaucania.dti.security.FuncionarioPrincipal;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.server.ResponseStatusException;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Testcontainers(disabledWithoutDocker = true)
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({InduccionService.class, InduccionRepositoryImpl.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class InduccionPostgresIntegrationTest {
    @Container static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");
    @Autowired JdbcTemplate jdbc;
    @Autowired InduccionService service;
    @Autowired PlatformTransactionManager transactionManager;
    TransactionTemplate tx;
    int creatorId;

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

    @BeforeEach void prepareTransactionTemplate() {
        tx = new TransactionTemplate(transactionManager);
    }

    @BeforeEach void cleanModuleRowsAndCreateActor() {
        jdbc.update("DELETE FROM public.ficha_induccion");
        jdbc.update("DELETE FROM public.categoria_induccion");
        int unit = jdbc.queryForObject("""
                INSERT INTO public.unidad_organizacional(nombre_unidad_org,tipo_nivel)
                VALUES ('Unidad integración inducción','Departamento') RETURNING id_unidad_org
                """, Integer.class);
        String rut = String.format("%08d-%s", Math.abs(UUID.randomUUID().hashCode() % 100_000_000), "1");
        creatorId = jdbc.queryForObject("""
                INSERT INTO public.funcionario(
                    id_unidad_org,rut,primer_nombre,primer_apellido,correo_institucional,cargo,
                    vinculo_institucional,estado_operativo,fecha_ingreso
                ) VALUES (?,?, 'Test','Induccion',?,'Practicante','PRACTICANTE','Activo',CURRENT_DATE)
                RETURNING id_funcionario
                """, Integer.class, unit, rut, UUID.randomUUID() + "@example.invalid");
    }

    @Test void categoriesAreCreatedDynamicallyAndNormalizedNamesReuseExistingRows() {
        var first = tx.execute(status -> service.crearCategoria("  Accesos   y plataformas "));
        var reused = tx.execute(status -> service.crearCategoria("accesos y PLATAFORMAS"));
        assertTrue(first.creada());
        assertFalse(reused.creada());
        assertEquals(first.categoria().idCategoriaInduccion(), reused.categoria().idCategoriaInduccion());
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM public.categoria_induccion", Integer.class));
        assertThrows(ResponseStatusException.class, () -> tx.execute(status -> service.renombrarCategoria(
                first.categoria().idCategoriaInduccion(), "   ")));
    }

    @Test void fichaMayHaveSeveralOrNoCategoriesAndCategoryFilterDoesNotDuplicateCards() {
        CategoriaDto a = tx.execute(status -> service.crearCategoria("Correo").categoria());
        CategoriaDto b = tx.execute(status -> service.crearCategoria("Plataformas").categoria());
        var categorized = tx.execute(status -> service.crearFicha(
                new CrearFichaRequest("Correo institucional", "Configuración de correo", List.of(a.idCategoriaInduccion(), b.idCategoriaInduccion()), null, "Publicado"), creatorId));
        var uncategorized = tx.execute(status -> service.crearFicha(
                new CrearFichaRequest("Información DTI", "Información general", List.of(), null, "Publicado"), creatorId));
        tx.executeWithoutResult(status -> service.crearFicha(
                new CrearFichaRequest("Borrador correo", "Solo administración", List.of(a.idCategoriaInduccion()), null, "Borrador"), creatorId));

        var byFirst = tx.execute(status -> service.listarFichas(null, a.idCategoriaInduccion(), false, null, true, 0, 24));
        var bySecond = tx.execute(status -> service.listarFichas(null, b.idCategoriaInduccion(), false, null, true, 0, 24));
        var withoutCategory = tx.execute(status -> service.listarFichas(null, null, true, null, true, 0, 24));
        var practitionerView = tx.execute(status -> service.listarFichas(null, null, false, "Borrador", false, 0, 24));

        assertEquals(2, categorized.categorias().size());
        assertEquals(2, byFirst.totalElementos());
        assertEquals(1, bySecond.totalElementos());
        assertEquals(1, byFirst.contenido().stream().filter(ficha -> ficha.idFicha() == categorized.idFicha()).count());
        assertEquals(1, withoutCategory.totalElementos());
        assertEquals(uncategorized.idFicha(), withoutCategory.contenido().getFirst().idFicha());
        assertEquals(2, practitionerView.totalElementos());
        assertTrue(practitionerView.contenido().stream().allMatch(ficha -> "Publicado".equals(ficha.estadoFicha())));
    }

    @Test void draftCanBeEditedAndPublishedWithItsCategoryRelationshipPreserved() {
        CategoriaDto category = tx.execute(status -> service.crearCategoria("Publicación").categoria());
        var draft = tx.execute(status -> service.crearFicha(
                new CrearFichaRequest("Borrador inicial", "Resumen inicial", List.of(category.idCategoriaInduccion()), null, "Borrador"), creatorId));

        assertThrows(ResponseStatusException.class, () -> service.obtenerFicha(draft.idFicha(), false));
        var edited = tx.execute(status -> service.editarFicha(draft.idFicha(), new EditarFichaRequest(
                "Guía publicada", "Resumen actualizado", List.of(category.idCategoriaInduccion()), "https://example.invalid/guia", "Publicado")));

        assertEquals("Guía publicada", edited.titulo());
        assertEquals("Publicado", edited.estadoFicha());
        assertEquals(List.of(category.idCategoriaInduccion()), edited.categorias().stream()
                .map(CategoriaDto::idCategoriaInduccion).toList());
        assertEquals(edited.idFicha(), service.obtenerFicha(draft.idFicha(), false).idFicha());
    }

    @Test void deletingCategoryRemovesOnlyItsLinksPreservesOtherCategoriesAndUpdatesFichaTimestamp() {
        CategoriaDto remove = tx.execute(status -> service.crearCategoria("Correo").categoria());
        CategoriaDto preserve = tx.execute(status -> service.crearCategoria("Herramientas").categoria());
        var shared = tx.execute(status -> service.crearFicha(
                new CrearFichaRequest("Ficha compartida", "Mantener relación restante", List.of(remove.idCategoriaInduccion(), preserve.idCategoriaInduccion()), null, "Publicado"), creatorId));
        var onlyOne = tx.execute(status -> service.crearFicha(
                new CrearFichaRequest("Solo una categoría", "Quedará sin categoría", List.of(remove.idCategoriaInduccion()), null, "Publicado"), creatorId));
        jdbc.update("UPDATE public.ficha_induccion SET fecha_ultima_modificacion=now()-interval '1 hour' WHERE id_ficha IN (?,?)", shared.idFicha(), onlyOne.idFicha());

        var preview = tx.execute(status -> service.vistaPreviaEliminacionCategoria(remove.idCategoriaInduccion()));
        var result = tx.execute(status -> service.eliminarCategoria(remove.idCategoriaInduccion(), "\"" + preview.revision() + "\""));

        assertEquals(2, result.asociacionesEliminadas());
        ResponseStatusException missing = assertThrows(ResponseStatusException.class,
                () -> tx.execute(status -> service.vistaPreviaEliminacionCategoria(remove.idCategoriaInduccion())));
        assertEquals(HttpStatus.NOT_FOUND, missing.getStatusCode());
        assertEquals(List.of(preserve.idCategoriaInduccion()), jdbc.query(
                "SELECT id_categoria_induccion FROM public.ficha_induccion_categoria WHERE id_ficha=? ORDER BY id_categoria_induccion",
                (rs, row) -> rs.getInt(1), shared.idFicha()));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM public.ficha_induccion_categoria WHERE id_ficha=?", Integer.class, onlyOne.idFicha()));
        assertTrue(jdbc.queryForObject("SELECT fecha_ultima_modificacion > now()-interval '1 minute' FROM public.ficha_induccion WHERE id_ficha=?", Boolean.class, shared.idFicha()));
        assertTrue(jdbc.queryForObject("SELECT fecha_ultima_modificacion > now()-interval '1 minute' FROM public.ficha_induccion WHERE id_ficha=?", Boolean.class, onlyOne.idFicha()));
    }

    @Test void staleCategoryPreviewFailsWithoutRemovingAnyAssociation() {
        CategoriaDto target = tx.execute(status -> service.crearCategoria("Accesos").categoria());
        CategoriaDto other = tx.execute(status -> service.crearCategoria("Procedimientos").categoria());
        var ficha = tx.execute(status -> service.crearFicha(
                new CrearFichaRequest("Ficha concurrente", "Descripción", List.of(target.idCategoriaInduccion(), other.idCategoriaInduccion()), null, "Publicado"), creatorId));
        jdbc.update("UPDATE public.ficha_induccion SET fecha_ultima_modificacion=now()-interval '1 hour' WHERE id_ficha=?", ficha.idFicha());
        var preview = tx.execute(status -> service.vistaPreviaEliminacionCategoria(target.idCategoriaInduccion()));
        tx.executeWithoutResult(status -> service.editarFicha(ficha.idFicha(), new EditarFichaRequest(
                ficha.titulo(), ficha.bajadaResumen(), List.of(other.idCategoriaInduccion()), null, ficha.estadoFicha())));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> tx.execute(status -> service.eliminarCategoria(target.idCategoriaInduccion(), preview.revision())));
        assertEquals(HttpStatus.PRECONDITION_FAILED, error.getStatusCode());
        assertNotNull(service.obtenerFicha(ficha.idFicha(), true));
        assertTrue(jdbc.queryForObject("SELECT fecha_ultima_modificacion > now()-interval '1 minute' FROM public.ficha_induccion WHERE id_ficha=?", Boolean.class, ficha.idFicha()));
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM public.categoria_induccion WHERE id_categoria_induccion=?", Integer.class, target.idCategoriaInduccion()));
        assertEquals(List.of(other.idCategoriaInduccion()), jdbc.query(
                "SELECT id_categoria_induccion FROM public.ficha_induccion_categoria WHERE id_ficha=? ORDER BY id_categoria_induccion",
                (rs, row) -> rs.getInt(1), ficha.idFicha()));
    }

    @Test void transactionRollbackRestoresCategoryAssociationsAndModificationTimestamps() {
        CategoriaDto category = tx.execute(status -> service.crearCategoria("Políticas" ).categoria());
        var ficha = tx.execute(status -> service.crearFicha(
                new CrearFichaRequest("Rollback", "La asociación debe conservarse", List.of(category.idCategoriaInduccion()), null, "Publicado"), creatorId));
        jdbc.update("UPDATE public.ficha_induccion SET fecha_ultima_modificacion=now()-interval '1 hour' WHERE id_ficha=?", ficha.idFicha());
        var preview = tx.execute(status -> service.vistaPreviaEliminacionCategoria(category.idCategoriaInduccion()));
        var oldTimestamp = jdbc.queryForObject("SELECT fecha_ultima_modificacion FROM public.ficha_induccion WHERE id_ficha=?", java.time.OffsetDateTime.class, ficha.idFicha());

        assertThrows(IllegalStateException.class, () -> tx.executeWithoutResult(status -> {
            service.eliminarCategoria(category.idCategoriaInduccion(), preview.revision());
            throw new IllegalStateException("Simulated failure before transaction commit");
        }));

        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM public.categoria_induccion WHERE id_categoria_induccion=?", Integer.class, category.idCategoriaInduccion()));
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM public.ficha_induccion_categoria WHERE id_ficha=? AND id_categoria_induccion=?", Integer.class, ficha.idFicha(), category.idCategoriaInduccion()));
        assertEquals(oldTimestamp, jdbc.queryForObject("SELECT fecha_ultima_modificacion FROM public.ficha_induccion WHERE id_ficha=?", java.time.OffsetDateTime.class, ficha.idFicha()));
    }

    @Test void invalidExternalUrlsAreRejectedBeforePersistingFichas() {
        assertThrows(ResponseStatusException.class, () -> tx.execute(status -> service.crearFicha(
                new CrearFichaRequest("Enlace inválido", "Resumen", List.of(), "javascript:alert(1)", "Publicado"), creatorId)));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM public.ficha_induccion", Integer.class));
    }

    @Test void createEndpointRejectsMissingCategoryWithoutPersistingFicha() throws Exception {
        int before = jdbc.queryForObject("SELECT count(*) FROM public.ficha_induccion", Integer.class);
        endpoint().perform(post("/api/induccion/fichas").contentType(MediaType.APPLICATION_JSON).content("""
                {"titulo":"Ficha inválida","bajadaResumen":"Resumen","categoriaIds":[2147483647],
                 "urlManualExterno":null,"estadoFicha":"Publicado"}
                """))
                .andExpect(status().isBadRequest());
        assertEquals(before, jdbc.queryForObject("SELECT count(*) FROM public.ficha_induccion", Integer.class));
    }

    @Test void editEndpointRejectsMissingCategoryWithoutPartiallyUpdatingFicha() throws Exception {
        CategoriaDto existing = tx.execute(status -> service.crearCategoria("Categoría existente").categoria());
        var ficha = tx.execute(status -> service.crearFicha(
                new CrearFichaRequest("Título original", "Resumen original", List.of(existing.idCategoriaInduccion()), null, "Publicado"), creatorId));
        var before = jdbc.queryForObject("SELECT fecha_ultima_modificacion FROM public.ficha_induccion WHERE id_ficha=?",
                java.time.OffsetDateTime.class, ficha.idFicha());

        endpoint().perform(put("/api/induccion/fichas/" + ficha.idFicha())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"titulo":"Título cambiado","bajadaResumen":"Resumen cambiado","categoriaIds":[2147483647],
                                 "urlManualExterno":null,"estadoFicha":"Publicado"}
                                """))
                .andExpect(status().isBadRequest());

        assertEquals("Título original", jdbc.queryForObject("SELECT titulo FROM public.ficha_induccion WHERE id_ficha=?", String.class, ficha.idFicha()));
        assertEquals("Resumen original", jdbc.queryForObject("SELECT bajada_resumen FROM public.ficha_induccion WHERE id_ficha=?", String.class, ficha.idFicha()));
        assertEquals(before, jdbc.queryForObject("SELECT fecha_ultima_modificacion FROM public.ficha_induccion WHERE id_ficha=?",
                java.time.OffsetDateTime.class, ficha.idFicha()));
        assertEquals(List.of(existing.idCategoriaInduccion()), jdbc.query(
                "SELECT id_categoria_induccion FROM public.ficha_induccion_categoria WHERE id_ficha=?",
                (rs, row) -> rs.getInt(1), ficha.idFicha()));
    }

    private MockMvc endpoint() {
        HandlerMethodArgumentResolver principalResolver = new HandlerMethodArgumentResolver() {
            @Override public boolean supportsParameter(MethodParameter parameter) {
                return parameter.hasParameterAnnotation(AuthenticationPrincipal.class);
            }
            @Override public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer container,
                    NativeWebRequest request, org.springframework.web.bind.support.WebDataBinderFactory binderFactory) {
                return new FuncionarioPrincipal(creatorId, "test@example.invalid", "Test", "PersonalDTI", "hash");
            }
        };
        return MockMvcBuilders.standaloneSetup(new InduccionController(service))
                .setCustomArgumentResolvers(principalResolver).build();
    }
}
