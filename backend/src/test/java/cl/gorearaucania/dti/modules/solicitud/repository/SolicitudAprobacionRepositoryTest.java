package cl.gorearaucania.dti.modules.solicitud.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import cl.gorearaucania.dti.modules.solicitud.repository.SolicitudAprobacionRepository.FuncionarioNuevo;
import cl.gorearaucania.dti.modules.solicitud.repository.SolicitudAprobacionRepository.UnidadSnapshot;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SolicitudAprobacionRepositoryTest {
    @Mock private SolicitudJpaQuery jpa;
    private SolicitudAprobacionRepository repository;

    @BeforeEach void setUp() { repository = new SolicitudAprobacionRepository(jpa); }

    @Test void buscaUnidadSnapshotConColumnasRealesYMapeaNombreYTipoNivel() {
        when(jpa.query(anyString(), any(SolicitudJpaQuery.RowMapper.class), any(Object[].class)))
                .thenReturn(List.of(new UnidadSnapshot("División de Administración y Finanzas", "División")));
        UnidadSnapshot snapshot = repository.buscarUnidadSnapshot(5);
        assertEquals("División de Administración y Finanzas", snapshot.nombre());
        assertEquals("División", snapshot.tipoNivel());
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jpa).query(sql.capture(), any(SolicitudJpaQuery.RowMapper.class), any(Object[].class));
        assertTrue(sql.getValue().contains("nombre_unidad_org AS nombre"));
        assertTrue(sql.getValue().contains("tipo_nivel::text AS tipo_nivel"));
        assertTrue(sql.getValue().contains("WHERE id_unidad_org = ?"));
    }

    @Test void insertaPisoUbicacionYCodigoMethasysEnColumnasExistentes() {
        when(jpa.queryForObject(anyString(), org.mockito.ArgumentMatchers.eq(Integer.class), any(Object[].class)))
                .thenReturn(81);
        FuncionarioNuevo funcionario = new FuncionarioNuevo(5, null, "12345678-5", "Ana", null,
                "Pérez", null, null, null, "ana@gore.cl", "Analista", "CONTRATA",
                LocalDate.parse("2026-11-13"), "Piso 8", 12345);
        Integer id = repository.crearFuncionario(funcionario);
        assertEquals(81, id);
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> parametros = ArgumentCaptor.forClass(Object[].class);
        verify(jpa).queryForObject(sql.capture(), org.mockito.ArgumentMatchers.eq(Integer.class), parametros.capture());
        assertTrue(sql.getValue().contains("fecha_ingreso, piso_ubicacion, codigo_methasys"));
        assertEquals("Piso 8", parametros.getValue()[13]);
        assertEquals(12345, parametros.getValue()[14]);
    }
}
