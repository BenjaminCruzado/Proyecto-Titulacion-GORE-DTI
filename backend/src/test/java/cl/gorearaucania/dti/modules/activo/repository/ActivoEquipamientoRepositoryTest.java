package cl.gorearaucania.dti.modules.activo.repository;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import cl.gorearaucania.dti.modules.activo.repository.ActivoEquipamientoRepository.ActivoAsignadoRow;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import cl.gorearaucania.dti.modules.activo.repository.ActivoJpaQuery;
import cl.gorearaucania.dti.modules.activo.repository.ActivoJpaQuery.RowMapper;

@ExtendWith(MockitoExtension.class)
class ActivoEquipamientoRepositoryTest {
    @Mock private ActivoJpaQuery jdbc;
    private ActivoEquipamientoRepository repository;

    @BeforeEach
    void setUp() { repository = new ActivoEquipamientoRepository(jdbc); }

    @Test
    void consultaSoloCustodiasVigentesYNoFiltraPorEstadoOperativo() {
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());

        repository.listarAsignacionesVigentes(15);

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).query(sql.capture(), any(RowMapper.class), any(Object[].class));
        assertTrue(sql.getValue().contains("aa.estado_custodia = 'Vigente'::public.asignacion_estado_custodia"));
        assertTrue(!sql.getValue().contains("estado_operativo ="));
        assertTrue(sql.getValue().contains("cp.modelo_especifico AS modelo_especifico_procesador"));
    }

    @Test
    void mapperLeeMarcaFamiliaYModeloEspecificoDelProcesador() throws Exception {
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());
        repository.listarAsignacionesVigentes(15);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<RowMapper<ActivoAsignadoRow>> mapper = ArgumentCaptor.forClass(RowMapper.class);
        verify(jdbc).query(anyString(), mapper.capture(), any(Object[].class));
        ActivoJpaQuery.JpaRow rs = org.mockito.Mockito.mock(ActivoJpaQuery.JpaRow.class);
        org.mockito.Mockito.lenient().when(rs.getString("marca_procesador")).thenReturn("Intel");
        org.mockito.Mockito.lenient().when(rs.getString("modelo_familia_procesador")).thenReturn("Core i7");
        org.mockito.Mockito.lenient().when(rs.getString("modelo_especifico_procesador")).thenReturn("13700K");

        ActivoAsignadoRow row = mapper.getValue().mapRow(rs, 0);

        assertEquals("Intel", row.marcaProcesador());
        assertEquals("Core i7", row.modeloFamiliaProcesador());
        assertEquals("13700K", row.modeloEspecificoProcesador());
    }

    @Test
    void consultaPendientesDeCorreccionPorSeparadoDeLaListaVigente() {
        when(jdbc.queryForObject(anyString(), org.mockito.ArgumentMatchers.eq(Long.class), any(Object[].class)))
                .thenReturn(2L);

        long pending = repository.contarPendientesRevision(15);

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).queryForObject(sql.capture(), org.mockito.ArgumentMatchers.eq(Long.class), any(Object[].class));
        assertTrue(sql.getValue().contains("'Pendiente_Correccion'::public.asignacion_estado_custodia"));
        org.junit.jupiter.api.Assertions.assertEquals(2L, pending);
    }
}
