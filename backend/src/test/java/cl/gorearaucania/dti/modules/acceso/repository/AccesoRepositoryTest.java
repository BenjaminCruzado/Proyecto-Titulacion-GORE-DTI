package cl.gorearaucania.dti.modules.acceso.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.ResultSet;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

@ExtendWith(MockitoExtension.class)
class AccesoRepositoryTest {
    @Mock private JdbcTemplate jdbc;
    private AccesoRepository repository;

    @BeforeEach
    void setUp() { repository = new AccesoRepository(jdbc); }

    @Test
    void listaElIdentificadorDeAccesoJuntoAlPermisoDeclarado() throws Exception {
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenAnswer(invocation -> {
            @SuppressWarnings("unchecked")
            RowMapper<AccesoRepository.SistemaAccesoRow> mapper = invocation.getArgument(1);
            ResultSet rs = mock(ResultSet.class);
            when(rs.getObject("id_acceso", Integer.class)).thenReturn(77);
            when(rs.getInt("id_sistema")).thenReturn(12);
            lenient().when(rs.getString("codigo_catalogo")).thenReturn("RESOURCE-12");
            lenient().when(rs.getString("grupo")).thenReturn("Accesos generales");
            lenient().when(rs.getString("nombre_sistema")).thenReturn("Comunicaciones");
            lenient().when(rs.getString("estado_sistema")).thenReturn("Activo");
            lenient().when(rs.getString("estado_acceso")).thenReturn("Habilitado");
            lenient().when(rs.getString("permiso_carpeta")).thenReturn("LECTURA");
            lenient().when(rs.getBoolean("es_carpeta_compartida")).thenReturn(true);
            return List.of(mapper.mapRow(rs, 0));
        });

        var filas = repository.listarSistemas(42, true);

        assertEquals(77, filas.getFirst().idAcceso());
        assertEquals(12, filas.getFirst().idSistema());
        assertEquals("LECTURA", filas.getFirst().permisoCarpeta());
        assertTrue(filas.getFirst().esCarpetaCompartida());
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).query(sql.capture(), any(RowMapper.class), any(Object[].class));
        assertTrue(sql.getValue().contains("SELECT a.id_acceso, s.id_sistema"));
        assertTrue(sql.getValue().contains("s.grupo = 'Carpetas compartidas en Drive'"));
        assertTrue(!sql.getValue().contains("jsonb_array_elements"));
    }

    @Test
    void dtoClasificaPorGrupoAunqueNoExistaAccesoNiPermiso() throws Exception {
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenAnswer(invocation -> {
            @SuppressWarnings("unchecked")
            RowMapper<AccesoRepository.SistemaAccesoRow> mapper = invocation.getArgument(1);
            ResultSet rs = mock(ResultSet.class);
            when(rs.getObject("id_acceso", Integer.class)).thenReturn(null);
            when(rs.getInt("id_sistema")).thenReturn(41);
            lenient().when(rs.getString("codigo_catalogo")).thenReturn("RESOURCE-NOT-CAR");
            lenient().when(rs.getString("grupo")).thenReturn("Carpetas compartidas en Drive");
            lenient().when(rs.getString("nombre_sistema")).thenReturn("Comunicaciones");
            lenient().when(rs.getString("estado_sistema")).thenReturn("Activo");
            lenient().when(rs.getString("estado_acceso")).thenReturn("Deshabilitado");
            lenient().when(rs.getString("permiso_carpeta")).thenReturn(null);
            when(rs.getBoolean("es_carpeta_compartida")).thenReturn(true);
            return List.of(mapper.mapRow(rs, 0));
        });

        var dto = repository.listarSistemas(42, true).getFirst();

        assertEquals(null, dto.idAcceso());
        assertEquals(null, dto.permisoCarpeta());
        assertTrue(dto.esCarpetaCompartida());
    }

    @Test
    void consultaNormalIncluyeCarpetasDeshabilitadasParaMantenerLaClasificacionDelCatalogo() {
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());

        repository.listarSistemas(42, false);

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).query(sql.capture(), any(RowMapper.class), any(Object[].class));
        assertTrue(sql.getValue().contains("OR s.grupo = 'Carpetas compartidas en Drive'"));
    }

    @Test
    void modoCatalogoCompletoUsaLaConsultaCompartidaSinExigirFuncionario() {
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());

        repository.listarSistemas(null, true);

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> argumentos = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).query(sql.capture(), any(RowMapper.class), argumentos.capture());
        assertTrue(sql.getValue().contains("FROM public.sistema_institucional s"));
        assertTrue(sql.getValue().contains("LEFT JOIN public.acceso_funcionario a"));
        assertTrue(sql.getValue().contains("(s.grupo = 'Carpetas compartidas en Drive') AS es_carpeta_compartida"));
        assertEquals(null, argumentos.getValue()[0]);
        assertEquals(true, argumentos.getValue()[1]);
    }

    @Test
    void creaAccesoDeCarpetaHabilitadoConPermisoYDevuelveId() {
        when(jdbc.queryForObject(anyString(), org.mockito.ArgumentMatchers.eq(Integer.class), any(Object[].class)))
                .thenReturn(991);

        Integer id = repository.crearCarpetaCompartida(42, 41, 7, "LECTURA");

        assertEquals(991, id);
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> argumentos = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).queryForObject(sql.capture(), org.mockito.ArgumentMatchers.eq(Integer.class), argumentos.capture());
        assertTrue(sql.getValue().contains("'Habilitado'::public.acceso_estado"));
        assertTrue(sql.getValue().contains("CAST(? AS public.permiso_carpeta)"));
        assertTrue(sql.getValue().contains("RETURNING id_acceso"));
        assertEquals(List.of(42, 41, 7, "LECTURA"), List.of(argumentos.getValue()));
    }

    @Test
    void actualizaSoloPermisoVerificandoFuncionarioAccesoYValorAnterior() {
        when(jdbc.update(anyString(), any(Object[].class))).thenReturn(1);

        int actualizadas = repository.actualizarPermisoCarpeta(42, 77, "LECTURA", "LECTURA Y ESCRITURA");

        assertEquals(1, actualizadas);
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> argumentos = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).update(sql.capture(), argumentos.capture());
        assertTrue(sql.getValue().contains("SET permiso_carpeta = CAST(? AS public.permiso_carpeta)"));
        assertTrue(sql.getValue().contains("WHERE id_acceso = ?"));
        assertTrue(sql.getValue().contains("AND id_funcionario = ?"));
        assertTrue(sql.getValue().contains("AND permiso_carpeta IS NOT NULL"));
        assertTrue(sql.getValue().contains("AND permiso_carpeta = CAST(? AS public.permiso_carpeta)"));
        assertEquals(List.of("LECTURA Y ESCRITURA", 77, 42, "LECTURA"), List.of(argumentos.getValue()));
        assertTrue(!sql.getValue().contains("SET estado_acceso ="));
        assertTrue(!sql.getValue().contains("observaciones ="));
    }

    @Test
    void actualizaEstadoYPermisoDeCarpetaAtomicaYComparandoValoresPrevios() {
        when(jdbc.update(anyString(), any(Object[].class))).thenReturn(1);

        int actualizadas = repository.actualizarEstadoPermisoCarpeta(42, 77, 7,
                "Habilitado", "Deshabilitado", "LECTURA Y ESCRITURA", null);

        assertEquals(1, actualizadas);
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> argumentos = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).update(sql.capture(), argumentos.capture());
        assertTrue(sql.getValue().contains("SET estado_acceso = CAST(? AS public.acceso_estado)"));
        assertTrue(sql.getValue().contains("permiso_carpeta = CAST(? AS public.permiso_carpeta)"));
        assertTrue(sql.getValue().contains("AND id_funcionario = ?"));
        assertTrue(sql.getValue().contains("estado_acceso = CAST(? AS public.acceso_estado)"));
        assertTrue(sql.getValue().contains("permiso_carpeta IS NOT DISTINCT FROM CAST(? AS public.permiso_carpeta)"));
        assertEquals(java.util.Arrays.asList("Deshabilitado", null, 7, 77, 42, "Habilitado", "LECTURA Y ESCRITURA"),
                java.util.Arrays.asList(argumentos.getValue()));
    }
}
