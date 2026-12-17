package cl.gorearaucania.dti.modules.activo.repository;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import cl.gorearaucania.dti.modules.activo.repository.ActivoJpaQuery;
import cl.gorearaucania.dti.modules.activo.repository.ActivoJpaQuery.RowMapper;

@ExtendWith(MockitoExtension.class)
class HistorialActivoRepositoryTest {
    @Mock private ActivoJpaQuery jdbc;

    @Test void conteosDeTodasLasClasesDeclaranElAliasUsadoPorElFiltro(){
        when(jdbc.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(0L);
        var repository=new HistorialActivoRepository(jdbc);
        for(String clase:List.of("todos","movimientos","tecnicas")) repository.contar(42,clase);
        ArgumentCaptor<String> sql=ArgumentCaptor.forClass(String.class);
        verify(jdbc,org.mockito.Mockito.times(3)).queryForObject(sql.capture(),eq(Long.class),any(Object[].class));
        assertTrue(sql.getAllValues().stream().allMatch(s->s.contains("FROM public.historial_activo h WHERE h.id_activo = ?")));
        assertTrue(sql.getAllValues().get(1).contains("h.tipo_movimiento::text <> 'Modificacion_Activo'"));
        assertTrue(sql.getAllValues().get(2).contains("h.tipo_movimiento::text = 'Modificacion_Activo'"));
    }

    @Test void listadoDeTodosLosFiltrosUsaElMismoAliasYSeparaMovimientosDeTecnicas(){
        when(jdbc.query(anyString(),any(ActivoJpaQuery.RowMapper.class),any(Object[].class))).thenReturn(List.of());
        var repository=new HistorialActivoRepository(jdbc);
        for(String clase:List.of("todos","movimientos","tecnicas")) repository.listar(42,clase,20,0);
        ArgumentCaptor<String> sql=ArgumentCaptor.forClass(String.class);
        verify(jdbc,org.mockito.Mockito.times(3)).query(sql.capture(),any(ActivoJpaQuery.RowMapper.class),any(Object[].class));
        assertTrue(sql.getAllValues().stream().allMatch(s->s.contains("FROM public.historial_activo h")));
        assertTrue(sql.getAllValues().get(1).contains("h.tipo_movimiento::text <> 'Modificacion_Activo'"));
        assertTrue(sql.getAllValues().get(2).contains("h.tipo_movimiento::text = 'Modificacion_Activo'"));
    }

    @Test void historialOrdenaLosEventosDelMasRecienteAlMasAntiguo(){
        when(jdbc.query(anyString(),any(RowMapper.class),any(Object[].class))).thenReturn(List.of());
        var repository=new HistorialActivoRepository(jdbc);
        repository.listar(42,"todos",20,0);

        ArgumentCaptor<String> sql=ArgumentCaptor.forClass(String.class);
        verify(jdbc).query(sql.capture(),any(RowMapper.class),any(Object[].class));
        assertTrue(sql.getValue().contains("ORDER BY h.fecha_movimiento DESC, h.id_historial_activo DESC"));
    }
}
