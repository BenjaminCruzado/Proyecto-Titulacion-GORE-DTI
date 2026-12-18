package cl.gorearaucania.dti.modules.funcionario.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.when;

import cl.gorearaucania.dti.modules.funcionario.entity.FuncionarioEntity;
import cl.gorearaucania.dti.modules.funcionario.entity.UnidadOrganizacionalEntity;
import cl.gorearaucania.dti.modules.funcionario.repository.FuncionarioRepository;
import java.time.LocalDate;
import java.util.Optional;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class FuncionarioServiceTest {
    @Mock private FuncionarioRepository repository;
    @InjectMocks private FuncionarioService service;

    @Test
    void buscaPaginadaNormalizaTextoYFiltraUnidadExacta() {
        when(repository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(Page.empty());

        var result = service.buscar("  Gonz  ", 12, 1, 25, "rut,desc");

        assertEquals(0, result.totalElementos());
        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(repository).findAll(any(Specification.class), captor.capture());
        assertEquals(PageRequest.of(1, 25, org.springframework.data.domain.Sort.by("rut").descending()
                .and(org.springframework.data.domain.Sort.by("idFuncionario"))), captor.getValue());
    }

    @Test
    void directorioSinFiltrosBuscaTodoConPaginacionPorDefecto() {
        when(repository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(Page.empty());

        service.buscar(null, null, 0, 20, null);

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(repository).findAll(any(Specification.class), captor.capture());
        assertEquals(20, captor.getValue().getPageSize());
        assertEquals(0, captor.getValue().getPageNumber());
        assertEquals(java.util.List.of("primerApellido", "primerNombre", "idFuncionario"),
                captor.getValue().getSort().stream().map(org.springframework.data.domain.Sort.Order::getProperty).toList());
    }

    @Test
    void busquedaVaciaSeTrataComoAusenciaDeTexto() {
        when(repository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(Page.empty());

        service.buscar("   ", null, 0, 20, null);

        verify(repository).findAll(any(Specification.class), any(Pageable.class));
    }

    @Test
    void rechazaTamanoFueraDelLimite() {
        assertThrows(ResponseStatusException.class, () -> service.buscar(null, null, 0, 101, null));
    }

    @Test
    void busquedaDeJefaturaNormalizaEspaciosYDevuelvePagina() {
        when(repository.buscarCoincidenciasJefatura(eq("Maria Gonzalez"), any(Pageable.class)))
                .thenReturn(Page.empty());

        var resultado = service.buscarCoincidenciasJefatura("  María   González  ", 0, 10);

        assertEquals(0, resultado.totalElementos());
        verify(repository).buscarCoincidenciasJefatura(eq("Maria Gonzalez"), any(Pageable.class));
    }

    @Test
    void normalizaTildesEnBusquedasDelDirectorioYJefaturas() {
        when(repository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(Page.empty());
        when(repository.buscarCoincidenciasJefatura(eq("Benjamin Nunez"), any(Pageable.class))).thenReturn(Page.empty());

        service.buscar("Benjamín", null, 0, 20, null);
        service.buscarCoincidenciasJefatura("Benjamín Núñez", 0, 10);

        verify(repository).findAll(any(Specification.class), any(Pageable.class));
        verify(repository).buscarCoincidenciasJefatura(eq("Benjamin Nunez"), any(Pageable.class));
    }

    @Test
    void directorioSeparaTodasLasPalabrasDeLaBusqueda() {
        when(repository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(Page.empty());

        service.buscar("  Benjamín   Cruzado Fuentes  ", null, 0, 20, null);

        verify(repository).findAll(any(Specification.class), any(Pageable.class));
        assertEquals(java.util.List.of("Benjamin", "Cruzado", "Fuentes"),
                FuncionarioService.terminosBusqueda("  Benjamín   Cruzado Fuentes  "));
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void cadaTerminoSeBuscaEnTodosLosCamposYSeExigenTodosLosTerminos() {
        Root<FuncionarioEntity> root = mock(Root.class);
        CriteriaQuery<?> query = mock(CriteriaQuery.class);
        CriteriaBuilder builder = mock(CriteriaBuilder.class);
        Path<String> path = mock(Path.class);
        Expression<String> expression = mock(Expression.class);
        Predicate predicate = mock(Predicate.class);
        doReturn(path).when(root).get(any(String.class));
        when(builder.coalesce(any(Expression.class), any(String.class))).thenReturn(expression);
        when(builder.lower(any(Expression.class))).thenReturn(expression);
        when(builder.upper(any(Expression.class))).thenReturn(expression);
        when(builder.literal(any(String.class))).thenReturn(expression);
        when(builder.function(eq("translate"), eq(String.class), any(Expression.class), any(Expression.class),
                any(Expression.class))).thenReturn(expression);
        when(builder.function(eq("regexp_replace"), eq(String.class), any(Expression.class),
                any(Expression.class), any(Expression.class), any(Expression.class))).thenReturn(expression);
        when(builder.function(eq("concat"), eq(String.class), any(Expression.class),
                any(Expression.class))).thenReturn(expression);
        when(builder.like(any(Expression.class), any(String.class))).thenReturn(predicate);
        when(builder.or(any(Predicate[].class))).thenReturn(predicate);
        when(builder.and(any(Predicate[].class))).thenReturn(predicate);

        Specification<FuncionarioEntity> specification = FuncionarioService.especificacionBusqueda(
                List.of("benjamin", "cruzado"), null);
        specification.toPredicate(root, query, builder);

        org.mockito.ArgumentCaptor<String> patterns = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(builder, times(12)).like(any(Expression.class), patterns.capture());
        assertEquals(5, patterns.getAllValues().stream().filter("%benjamin%"::equals).count());
        assertEquals(1, patterns.getAllValues().stream().filter("%BENJAMIN%"::equals).count());
        assertEquals(5, patterns.getAllValues().stream().filter("%cruzado%"::equals).count());
        assertEquals(1, patterns.getAllValues().stream().filter("%CRUZADO%"::equals).count());
        verify(builder, times(2)).or(any(Predicate[].class));
        verify(builder).and(any(Predicate[].class));
        verify(builder, times(2)).function(eq("regexp_replace"), eq(String.class), any(Expression.class),
                any(Expression.class), any(Expression.class), any(Expression.class));
        verify(builder, times(2)).function(eq("concat"), eq(String.class),
                any(Expression.class), any(Expression.class));
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void especificacionCombinaUnidadYEstadoInactivoEnLaMismaConsulta() {
        Root<FuncionarioEntity> root = mock(Root.class);
        Path<Object> path = mock(Path.class);
        CriteriaQuery<?> query = mock(CriteriaQuery.class);
        CriteriaBuilder builder = mock(CriteriaBuilder.class);
        Predicate predicate = mock(Predicate.class);
        doReturn(path).when(root).get(any(String.class));
        doReturn(path).when(path).get(any(String.class));
        doReturn(predicate).when(builder).equal(any(Expression.class), any(Object.class));
        doReturn(predicate).when(builder).notEqual(any(Expression.class), any(Object.class));
        when(builder.and(any(Predicate[].class))).thenReturn(predicate);

        FuncionarioService.especificacionBusqueda(List.of(), 10, "INACTIVOS")
                .toPredicate(root, query, builder);

        verify(builder).equal(path, 10);
        verify(builder).notEqual(path, FuncionarioEntity.EstadoOperativo.Activo);
        verify(builder).and(any(Predicate[].class));
    }

    @Test
    void busquedaDeJefaturaRequiereTextoYValidaPaginacion() {
        assertThrows(ResponseStatusException.class, () -> service.buscarCoincidenciasJefatura(" ", 0, 10));
        assertThrows(ResponseStatusException.class, () -> service.buscarCoincidenciasJefatura("nombre", 0, 101));
    }

    @Test
    void detalleIncluyeDatosPersonalesYSiglaDesdeLasEntidadesExistentes() {
        FuncionarioEntity funcionario = mock(FuncionarioEntity.class);
        UnidadOrganizacionalEntity unidad = mock(UnidadOrganizacionalEntity.class);
        when(repository.findWithUnidadAndJefeDirectoByIdFuncionario(55)).thenReturn(Optional.of(funcionario));
        when(funcionario.getIdFuncionario()).thenReturn(55);
        when(funcionario.getRut()).thenReturn("20354384-0");
        when(funcionario.getPrimerNombre()).thenReturn("Ana");
        when(funcionario.getPrimerApellido()).thenReturn("Pérez");
        when(funcionario.getCodigoMethasys()).thenReturn(1234);
        when(funcionario.getTelefonoPersonal()).thenReturn("912345678");
        when(funcionario.getCorreoPersonal()).thenReturn("ana@example.cl");
        when(funcionario.getEstadoOperativo()).thenReturn("Activo");
        when(funcionario.getUnidadOrganizacional()).thenReturn(unidad);
        when(unidad.getIdUnidadOrg()).thenReturn(7);
        when(unidad.getNombreUnidadOrg()).thenReturn("Administración");
        when(unidad.getSigla()).thenReturn("ADM");
        when(funcionario.getFechaIngreso()).thenReturn(LocalDate.of(2020, 1, 2));

        var detalle = service.obtener(55);

        assertEquals("912345678", detalle.telefonoPersonal());
        assertEquals("ana@example.cl", detalle.correoPersonal());
        assertEquals("ADM", detalle.unidad().sigla());
        assertEquals("Activo", detalle.estadoOperativo());
        assertNull(detalle.dependenciaJerarquica());
        assertNull(detalle.siglaDependenciaJerarquica());
    }

    @Test
    void detalleIncluyeLaUnidadPadreInmediataYSuSigla() {
        FuncionarioEntity funcionario = mock(FuncionarioEntity.class);
        UnidadOrganizacionalEntity unidad = mock(UnidadOrganizacionalEntity.class);
        UnidadOrganizacionalEntity padre = mock(UnidadOrganizacionalEntity.class);
        when(repository.findWithUnidadAndJefeDirectoByIdFuncionario(56)).thenReturn(Optional.of(funcionario));
        when(funcionario.getIdFuncionario()).thenReturn(56);
        when(funcionario.getUnidadOrganizacional()).thenReturn(unidad);
        when(unidad.getIdUnidadOrg()).thenReturn(7);
        when(unidad.getNombreUnidadOrg()).thenReturn("Sección de Finanzas");
        when(unidad.getUnidadPadre()).thenReturn(padre);
        when(padre.getIdUnidadOrg()).thenReturn(3);
        when(padre.getNombreUnidadOrg()).thenReturn("Departamento de Administración");
        when(padre.getSigla()).thenReturn("DADM");

        var detalle = service.obtener(56);

        assertEquals("Departamento de Administración", detalle.dependenciaJerarquica());
        assertEquals("DADM", detalle.siglaDependenciaJerarquica());
        assertEquals(3, detalle.unidad().idUnidadPadre());
    }

    @Test
    void dependenciaSinSiglaMantieneElNombreYDevuelveSiglaNula() {
        FuncionarioEntity funcionario = mock(FuncionarioEntity.class);
        UnidadOrganizacionalEntity unidad = mock(UnidadOrganizacionalEntity.class);
        UnidadOrganizacionalEntity padre = mock(UnidadOrganizacionalEntity.class);
        when(repository.findWithUnidadAndJefeDirectoByIdFuncionario(57)).thenReturn(Optional.of(funcionario));
        when(funcionario.getIdFuncionario()).thenReturn(57);
        when(funcionario.getUnidadOrganizacional()).thenReturn(unidad);
        when(unidad.getIdUnidadOrg()).thenReturn(8);
        when(unidad.getNombreUnidadOrg()).thenReturn("Unidad de Compras");
        when(unidad.getUnidadPadre()).thenReturn(padre);
        when(padre.getIdUnidadOrg()).thenReturn(4);
        when(padre.getNombreUnidadOrg()).thenReturn("Departamento de Finanzas");

        var detalle = service.obtener(57);

        assertEquals("Departamento de Finanzas", detalle.dependenciaJerarquica());
        assertNull(detalle.siglaDependenciaJerarquica());
    }
}
