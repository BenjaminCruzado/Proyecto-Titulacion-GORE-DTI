package cl.gorearaucania.dti.modules.acceso.repository;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import cl.gorearaucania.dti.common.persistence.JpaQueryExecutor;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;

class AccesoRepositoryTest {
    private JpaQueryExecutor jpa;
    private AccesoRepository repository;

    @BeforeEach void setUp() { jpa = mock(JpaQueryExecutor.class); repository = new AccesoRepository(jpa); }

    @Test void listaElIdentificadorDeAccesoJuntoAlPermisoDeclarado() {
        when(jpa.query(anyString(), ArgumentMatchers.<JpaQueryExecutor.RowMapper<AccesoRepository.SistemaAccesoRow>>any(), any(Object[].class)))
                .thenReturn(List.of(new AccesoRepository.SistemaAccesoRow(77, 12, "RESOURCE-12", "Accesos generales", null,
                        "Comunicaciones", null, "Activo", "Habilitado", null, "LECTURA", true)));
        var rows = repository.listarSistemas(42, true);
        assertEquals(77, rows.getFirst().idAcceso());
        assertEquals(12, rows.getFirst().idSistema());
        assertEquals("LECTURA", rows.getFirst().permisoCarpeta());
        assertTrue(rows.getFirst().esCarpetaCompartida());
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jpa).query(sql.capture(), any(JpaQueryExecutor.RowMapper.class), any(Object[].class));
        assertTrue(sql.getValue().contains("SELECT a.id_acceso, s.id_sistema"));
        assertTrue(sql.getValue().contains("s.grupo = 'Carpetas compartidas en Drive'"));
        assertFalse(sql.getValue().contains("jsonb_array_elements"));
    }

    @Test void dtoClasificaPorGrupoAunqueNoExistaAccesoNiPermiso() {
        when(jpa.query(anyString(), ArgumentMatchers.<JpaQueryExecutor.RowMapper<AccesoRepository.SistemaAccesoRow>>any(), any(Object[].class)))
                .thenReturn(List.of(new AccesoRepository.SistemaAccesoRow(null, 41, "RESOURCE-NOT-CAR", "Carpetas compartidas en Drive",
                        null, "Comunicaciones", null, "Activo", "Deshabilitado", null, null, true)));
        var row = repository.listarSistemas(42, true).getFirst();
        assertNull(row.idAcceso());
        assertNull(row.permisoCarpeta());
        assertTrue(row.esCarpetaCompartida());
    }

    @Test void consultaNormalIncluyeCarpetasDeshabilitadasParaMantenerLaClasificacionDelCatalogo() {
        when(jpa.query(anyString(), ArgumentMatchers.<JpaQueryExecutor.RowMapper<AccesoRepository.SistemaAccesoRow>>any(), any(Object[].class))).thenReturn(List.of());
        repository.listarSistemas(42, false);
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jpa).query(sql.capture(), any(JpaQueryExecutor.RowMapper.class), any(Object[].class));
        assertTrue(sql.getValue().contains("OR s.grupo = 'Carpetas compartidas en Drive'"));
    }

    @Test void modoCatalogoCompletoUsaLaConsultaCompartidaSinExigirFuncionario() {
        when(jpa.query(anyString(), ArgumentMatchers.<JpaQueryExecutor.RowMapper<AccesoRepository.SistemaAccesoRow>>any(), any(Object[].class))).thenReturn(List.of());
        repository.listarSistemas(null, true);
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        verify(jpa).query(sql.capture(), any(JpaQueryExecutor.RowMapper.class), args.capture());
        assertTrue(sql.getValue().contains("FROM public.sistema_institucional s"));
        assertTrue(sql.getValue().contains("LEFT JOIN public.acceso_funcionario a"));
        assertTrue(sql.getValue().contains("(s.grupo = 'Carpetas compartidas en Drive') AS es_carpeta_compartida"));
        assertNull(args.getValue()[0]);
        assertEquals(true, args.getValue()[1]);
    }

    @Test void creaAccesoDeCarpetaHabilitadoConPermisoYDevuelveId() {
        when(jpa.queryForObject(anyString(), eq(Integer.class), any(Object[].class))).thenReturn(991);
        assertEquals(991, repository.crearCarpetaCompartida(42, 41, 7, "LECTURA"));
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        verify(jpa).queryForObject(sql.capture(), eq(Integer.class), args.capture());
        assertTrue(sql.getValue().contains("'Habilitado'::public.acceso_estado"));
        assertTrue(sql.getValue().contains("CAST(? AS public.permiso_carpeta)"));
        assertTrue(sql.getValue().contains("RETURNING id_acceso"));
        assertEquals(List.of(42, 41, 7, "LECTURA"), List.of(args.getValue()));
    }

    @Test void actualizaSoloPermisoVerificandoFuncionarioAccesoYValorAnterior() {
        when(jpa.update(anyString(), any(Object[].class))).thenReturn(1);
        assertEquals(1, repository.actualizarPermisoCarpeta(42, 77, "LECTURA", "LECTURA Y ESCRITURA"));
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        verify(jpa).update(sql.capture(), args.capture());
        assertTrue(sql.getValue().contains("SET permiso_carpeta = CAST(? AS public.permiso_carpeta)"));
        assertTrue(sql.getValue().contains("AND permiso_carpeta = CAST(? AS public.permiso_carpeta)"));
        assertEquals(List.of("LECTURA Y ESCRITURA", 77, 42, "LECTURA"), List.of(args.getValue()));
        assertFalse(sql.getValue().contains("SET estado_acceso ="));
    }

    @Test void actualizaEstadoYPermisoDeCarpetaAtomicaYComparandoValoresPrevios() {
        when(jpa.update(anyString(), any(Object[].class))).thenReturn(1);
        assertEquals(1, repository.actualizarEstadoPermisoCarpeta(42, 77, 7, "Habilitado", "Deshabilitado", "LECTURA Y ESCRITURA", null));
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        verify(jpa).update(sql.capture(), args.capture());
        assertTrue(sql.getValue().contains("SET estado_acceso = CAST(? AS public.acceso_estado)"));
        assertTrue(sql.getValue().contains("permiso_carpeta IS NOT DISTINCT FROM CAST(? AS public.permiso_carpeta)"));
        assertEquals(java.util.Arrays.asList("Deshabilitado", null, 7, 77, 42, "Habilitado", "LECTURA Y ESCRITURA"), java.util.Arrays.asList(args.getValue()));
    }
}
