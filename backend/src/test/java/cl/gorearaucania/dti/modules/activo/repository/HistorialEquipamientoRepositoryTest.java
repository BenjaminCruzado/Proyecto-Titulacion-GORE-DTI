package cl.gorearaucania.dti.modules.activo.repository;

import static org.junit.jupiter.api.Assertions.assertTrue;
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
class HistorialEquipamientoRepositoryTest {
    @Mock private ActivoJpaQuery jdbc;
    private HistorialEquipamientoRepository repository;

    @BeforeEach
    void setUp() { repository = new HistorialEquipamientoRepository(jdbc); }

    @Test
    void consultaSoloFuncionarioYEventosDeAsignacionODevolucionConOrdenEstable() {
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());

        repository.listarEventos(12, 20, 40);

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).query(sql.capture(), any(RowMapper.class), any(Object[].class));
        String query = sql.getValue();
        assertTrue(query.contains("h.id_funcionario = ?"));
        assertTrue(query.contains("h.fecha_movimiento"));
        assertTrue(query.contains("'Asignacion'::public.activo_tipo_movimiento"));
        assertTrue(query.contains("'Devolucion'::public.activo_tipo_movimiento"));
        assertTrue(query.contains("'Ingreso_Bodega'::public.activo_tipo_movimiento"));
        assertTrue(query.contains("te.nombre_tipo AS tipo_equipo"));
        assertTrue(query.contains("ai.marca"));
        assertTrue(query.contains("ai.modelo"));
        assertTrue(query.contains("ai.numero_serie"));
        assertTrue(query.contains("ai.identificador_visual"));
        assertTrue(query.contains("LEFT JOIN public.funcionario responsable"));
        assertTrue(query.contains("responsable.rut AS responsable_rut"));
        assertTrue(query.contains("ORDER BY h.fecha_movimiento DESC, h.id_historial_activo DESC"));
        assertTrue(query.contains("LIMIT ? OFFSET ?"));
        assertTrue(!query.contains("asignacion_activo"));
    }

    @Test
    void cuentaSoloMovimientosAsignacionYDevolucion() {
        when(jdbc.queryForObject(anyString(), org.mockito.ArgumentMatchers.eq(Long.class), any(Object[].class)))
                .thenReturn(2L);

        long total = repository.contarEventos(12);

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).queryForObject(sql.capture(), org.mockito.ArgumentMatchers.eq(Long.class), any(Object[].class));
        assertTrue(sql.getValue().contains("h.id_funcionario = ?"));
        assertTrue(sql.getValue().contains("'Asignacion'::public.activo_tipo_movimiento"));
        assertTrue(sql.getValue().contains("'Devolucion'::public.activo_tipo_movimiento"));
        org.junit.jupiter.api.Assertions.assertEquals(2L, total);
    }
}
