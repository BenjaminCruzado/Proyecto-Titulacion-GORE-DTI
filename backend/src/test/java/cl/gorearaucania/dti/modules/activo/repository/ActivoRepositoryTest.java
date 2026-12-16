package cl.gorearaucania.dti.modules.activo.repository;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import cl.gorearaucania.dti.modules.activo.repository.ActivoJpaQuery;
import cl.gorearaucania.dti.modules.activo.repository.ActivoJpaQuery.RowMapper;

@ExtendWith(MockitoExtension.class)
class ActivoRepositoryTest {
    @Mock private ActivoJpaQuery jdbc;

    @Test void consultaStockMantieneElPredicadoOperativoYBuscaEnEspecificaciones(){
        when(jdbc.queryForObject(anyString(),eq(Long.class),any(Object[].class))).thenReturn(0L);
        new ActivoRepository(jdbc).contarStock("16 GB",null,"Principal");
        ArgumentCaptor<String> sql=ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> args=ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).queryForObject(sql.capture(),eq(Long.class),args.capture());
        assertTrue(sql.getValue().contains("estado_operativo='Disponible'"));
        assertTrue(sql.getValue().contains("ai.id_bodega IS NULL"));
        assertTrue(sql.getValue().contains("estado_custodia='Vigente'"));
        assertTrue(sql.getValue().contains("dc.memoria_ram_gb::text"));
        assertTrue(sql.getValue().contains("ir.direccion_mac::text"));
        assertEquals(List.of("Principal","%16 GB%","%16 GB%","%16 GB%"),List.of(args.getValue()));
    }

    @Test void catalogosDeTextoAgrupanIgnorandoMayusculasYUsanDatosExistentes(){
        when(jdbc.query(anyString(),any(ActivoJpaQuery.RowMapper.class))).thenReturn(List.of());
        new ActivoRepository(jdbc).opciones();
        ArgumentCaptor<String> sql=ArgumentCaptor.forClass(String.class);
        verify(jdbc,times(7)).query(sql.capture(),any(ActivoJpaQuery.RowMapper.class));
        assertTrue(sql.getAllValues().get(0).contains("FROM public.activo_inventario"));
        assertTrue(sql.getAllValues().get(0).contains("GROUP BY LOWER(BTRIM(marca))"));
        assertTrue(sql.getAllValues().get(1).contains("GROUP BY LOWER(BTRIM(modelo))"));
        assertTrue(sql.getAllValues().get(2).contains("FROM public.detalle_computador"));
        assertTrue(sql.getAllValues().get(4).contains("GROUP BY LOWER(BTRIM(sistema_operativo))"));
    }

    @Test void duplicidadDeSerieSeConsultaPorMarcaYExcluyeElActivoEditado(){
        when(jdbc.queryForObject(anyString(),eq(Boolean.class),any(Object[].class))).thenReturn(true);
        assertTrue(new ActivoRepository(jdbc).existeNumeroSerie("Lenovo","ABC123",42));
        ArgumentCaptor<String> sql=ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> args=ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).queryForObject(sql.capture(),eq(Boolean.class),args.capture());
        assertTrue(sql.getValue().contains("marca=? AND numero_serie=? AND id_activo<>?"));
        assertEquals(List.of("Lenovo","ABC123",42),List.of(args.getValue()));
    }
}
