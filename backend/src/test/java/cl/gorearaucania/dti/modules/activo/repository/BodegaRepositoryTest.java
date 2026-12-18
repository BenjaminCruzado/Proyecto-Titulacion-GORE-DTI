package cl.gorearaucania.dti.modules.activo.repository;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import cl.gorearaucania.dti.modules.activo.repository.ActivoJpaQuery;
import cl.gorearaucania.dti.modules.activo.repository.ActivoJpaQuery.RowMapper;

@ExtendWith(MockitoExtension.class)
class BodegaRepositoryTest {
    @Mock private ActivoJpaQuery jdbc;
    private BodegaRepository repository;

    @BeforeEach
    void setUp() { repository = new BodegaRepository(jdbc); }

    @Test
    void listadoNormalYConteoExcluyenBajasYExigenUbicacion() {
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());
        when(jdbc.queryForObject(anyString(), org.mockito.ArgumentMatchers.eq(Long.class), any(Object[].class)))
                .thenReturn(0L);

        repository.listar(0, null, null, "", "", 20, 0);
        repository.contar(0, null, null, "", "");

        ArgumentCaptor<String> listadoSql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).query(listadoSql.capture(), any(RowMapper.class), any(Object[].class));
        assertTrue(listadoSql.getValue().contains("ai.id_bodega IS NOT NULL"));
        assertTrue(listadoSql.getValue().contains("ai.estado_operativo::text <> 'Dado de Baja'"));

        ArgumentCaptor<String> conteoSql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).queryForObject(conteoSql.capture(), org.mockito.ArgumentMatchers.eq(Long.class), any(Object[].class));
        assertTrue(conteoSql.getValue().contains("ai.id_bodega IS NOT NULL"));
        assertTrue(conteoSql.getValue().contains("ai.estado_operativo::text <> 'Dado de Baja'"));
    }

    @Test
    void filtroBajaListaYCuentaSoloBajasAunqueNoTenganBodegaYConservaCategoriaYBusqueda() {
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());
        when(jdbc.queryForObject(anyString(), org.mockito.ArgumentMatchers.eq(Long.class), any(Object[].class)))
                .thenReturn(0L);

        repository.listar(1, "Principal", null, "Dado de Baja", "Dell", 20, 0);
        repository.contar(1, "Principal", null, "Dado de Baja", "Dell");

        ArgumentCaptor<String> listadoSql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).query(listadoSql.capture(), any(RowMapper.class), any(Object[].class));
        assertTrue(listadoSql.getValue().contains("WHERE ai.estado_operativo::text = 'Dado de Baja'"));
        assertFalse(listadoSql.getValue().contains("ai.id_bodega IS NOT NULL"));
        assertFalse(listadoSql.getValue().contains("ai.id_bodega = ?"));
        assertTrue(listadoSql.getValue().contains("ai.categoria_equipo::text = ?"));
        assertTrue(listadoSql.getValue().contains("ILIKE ?"));

        ArgumentCaptor<String> conteoSql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).queryForObject(conteoSql.capture(), org.mockito.ArgumentMatchers.eq(Long.class), any(Object[].class));
        assertTrue(conteoSql.getValue().contains("WHERE ai.estado_operativo::text = 'Dado de Baja'"));
        assertFalse(conteoSql.getValue().contains("ai.id_bodega IS NOT NULL"));
        assertFalse(conteoSql.getValue().contains("ai.id_bodega = ?"));
        assertTrue(conteoSql.getValue().contains("ai.categoria_equipo::text = ?"));
        assertTrue(conteoSql.getValue().contains("ILIKE ?"));
    }

    @Test
    void cualquierOtroEstadoSeBuscaSoloEntreActivosAlmacenadosYNoIncluyeBajas() {
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());
        when(jdbc.queryForObject(anyString(), org.mockito.ArgumentMatchers.eq(Long.class), any(Object[].class)))
                .thenReturn(0L);

        repository.listar(0, null, null, "En Mantención", "", 20, 0);
        repository.contar(0, null, null, "En Mantención", "");

        ArgumentCaptor<String> listadoSql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).query(listadoSql.capture(), any(RowMapper.class), any(Object[].class));
        assertTrue(listadoSql.getValue().contains("ai.id_bodega IS NOT NULL"));
        assertTrue(listadoSql.getValue().contains("ai.estado_operativo::text <> 'Dado de Baja'"));
        assertTrue(listadoSql.getValue().contains("ai.estado_operativo::text = ?"));

        ArgumentCaptor<String> conteoSql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).queryForObject(conteoSql.capture(), org.mockito.ArgumentMatchers.eq(Long.class), any(Object[].class));
        assertTrue(conteoSql.getValue().contains("ai.id_bodega IS NOT NULL"));
        assertTrue(conteoSql.getValue().contains("ai.estado_operativo::text <> 'Dado de Baja'"));
        assertTrue(conteoSql.getValue().contains("ai.estado_operativo::text = ?"));
    }

    @Test
    void listadoBuscaPorIdentificadorSerieMarcaModeloYTipoYCombinaFiltros() {
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());

        repository.listar(4, "Principal", "Notebook", "", "INV-42", 25, 50);

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> parametros = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).query(sql.capture(), any(RowMapper.class), parametros.capture());
        assertTrue(sql.getValue().contains("ai.id_bodega = ?"));
        assertTrue(sql.getValue().contains("ai.categoria_equipo::text = ?"));
        assertTrue(sql.getValue().contains("te.nombre_tipo = ?"));
        assertTrue(sql.getValue().contains("ai.identificador_visual, ai.numero_serie, ai.marca, ai.modelo, te.nombre_tipo) ILIKE ?"));
        assertArrayEquals(new Object[] {4, "Principal", "Notebook", "%INV-42%", 25, 50L}, parametros.getValue());
    }
}
