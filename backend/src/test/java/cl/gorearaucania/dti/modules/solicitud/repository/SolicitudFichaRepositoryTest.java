package cl.gorearaucania.dti.modules.solicitud.repository;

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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

@ExtendWith(MockitoExtension.class)
class SolicitudFichaRepositoryTest {
    @Mock private JdbcTemplate jdbc;
    private SolicitudFichaRepository repository;

    @BeforeEach
    void setUp() { repository = new SolicitudFichaRepository(jdbc); }

    @Test
    void insertaConEnumYJsonbCasteadosYEstadoPendienteSinTicket() {
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());

        repository.insertarSiNoExiste("JANIS-1", "Habilitacion", "{\"dato\":1}");

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).query(sql.capture(), any(RowMapper.class), any(Object[].class));
        String query = sql.getValue();
        assertTrue(query.contains("INSERT INTO public.solicitud_ficha"));
        assertTrue(query.contains("(id_ticket, codigo_solicitud, tipo_solicitud"));
        assertTrue(query.contains("VALUES (NULL, ?, CAST(? AS public.solicitud_ficha_tipo)"));
        assertTrue(query.contains("CAST(? AS jsonb)"));
        assertTrue(query.contains("CAST('Pendiente' AS public.solicitud_ficha_estado)"));
        assertTrue(query.contains("ON CONFLICT (codigo_solicitud) DO NOTHING"));
        assertTrue(query.contains("RETURNING id_solicitud"));
        assertTrue(!query.contains("UPDATE"));
    }

    @Test
    void comparaTipoYPayloadComoJsonbAlResolverUnCodigoExistente() {
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());

        repository.buscarPorCodigo("JANIS-1", "Habilitacion", "{\"dato\":1}");

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).query(sql.capture(), any(RowMapper.class), any(Object[].class));
        assertTrue(sql.getValue().contains("tipo_solicitud = CAST(? AS public.solicitud_ficha_tipo)"));
        assertTrue(sql.getValue().contains("datos_json_recibidos = CAST(? AS jsonb)"));
        assertTrue(sql.getValue().contains("WHERE codigo_solicitud = ?"));
    }

    @Test
    void actualizaSoloUsuarioYComparaRevisionEsperada() {
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());

        repository.actualizarUsuarioPreparacion(12, 4, "{\"cargo\":\"Analista\"}");

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).query(sql.capture(), any(RowMapper.class), args.capture());
        assertTrue(sql.getValue().contains("jsonb_set(COALESCE(datos_json_preparacion"));
        assertTrue(sql.getValue().contains("'{usuario}'"));
        assertTrue(sql.getValue().contains("'{revision}'"));
        assertTrue(sql.getValue().contains("COALESCE((datos_json_preparacion->>'revision')::integer, 0) = ?"));
        assertTrue(sql.getValue().contains("estado_solicitud NOT IN"));
        org.junit.jupiter.api.Assertions.assertArrayEquals(
                new Object[] {"{\"cargo\":\"Analista\"}", 5, 12, 4}, args.getValue());
    }

    @Test
    void guardadoCompletoTambienEsCondicionalALaRevision() {
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());

        repository.actualizarPreparacion(12, 4, "{\"schemaVersion\":1,\"revision\":4}");

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).query(sql.capture(), any(RowMapper.class), args.capture());
        assertTrue(sql.getValue().contains("AND COALESCE((datos_json_preparacion->>'revision')::integer, 0) = ?"));
        org.junit.jupiter.api.Assertions.assertArrayEquals(
                new Object[] {"{\"schemaVersion\":1,\"revision\":4}", 5, 12, 4}, args.getValue());
    }

    @Test
    void consultaSnapshotSoloDeLaAuditoriaDeAprobacionMasReciente() {
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());

        repository.buscarSnapshotAprobacion(12);

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).query(sql.capture(), any(RowMapper.class), org.mockito.ArgumentMatchers.eq(12));
        assertTrue(sql.getValue().contains("FROM public.auditoria_ficha"));
        assertTrue(sql.getValue().contains("WHERE id_solicitud = ?"));
        assertTrue(sql.getValue().contains("Aprobacion_Habilitacion"));
        assertTrue(sql.getValue().contains("ORDER BY fecha_procesamiento DESC, id_auditoria DESC"));
    }
}
