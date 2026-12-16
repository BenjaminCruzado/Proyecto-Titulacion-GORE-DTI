package cl.gorearaucania.dti.modules.solicitud.repository;

import static org.junit.jupiter.api.Assertions.assertFalse;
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
import cl.gorearaucania.dti.modules.solicitud.repository.SolicitudJpaQuery;
import cl.gorearaucania.dti.modules.solicitud.repository.SolicitudJpaQuery.RowMapper;

@ExtendWith(MockitoExtension.class)
class SolicitudFichaRepositoryTest {
    @Mock private SolicitudJpaQuery jpa;
    private SolicitudFichaRepository repository;

    @BeforeEach
    void setUp() { repository = new SolicitudFichaRepository(jpa); }

    @Test
    void insertaConEnumYJsonbCasteadosYEstadoRecibidaSinTicket() {
        when(jpa.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());

        repository.insertarSiNoExiste("JANIS-1", "Habilitacion", "{\"dato\":1}");

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jpa).query(sql.capture(), any(RowMapper.class), any(Object[].class));
        String query = sql.getValue();
        assertTrue(query.contains("INSERT INTO public.solicitud_ficha"));
        assertTrue(query.contains("(id_ticket, codigo_solicitud, tipo_solicitud"));
        assertTrue(query.contains("VALUES (NULL, ?, CAST(? AS public.solicitud_ficha_tipo)"));
        assertTrue(query.contains("CAST(? AS jsonb)"));
        assertTrue(query.contains("CAST('Recibida' AS public.solicitud_ficha_estado)"));
        assertTrue(query.contains("ON CONFLICT (codigo_solicitud) DO NOTHING"));
        assertTrue(query.contains("RETURNING id_solicitud"));
        assertTrue(!query.contains("UPDATE"));
    }

    @Test
    void comparaTipoYPayloadComoJsonbAlResolverUnCodigoExistente() {
        when(jpa.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());

        repository.buscarPorCodigo("JANIS-1", "Habilitacion", "{\"dato\":1}");

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jpa).query(sql.capture(), any(RowMapper.class), any(Object[].class));
        assertTrue(sql.getValue().contains("tipo_solicitud = CAST(? AS public.solicitud_ficha_tipo)"));
        assertTrue(sql.getValue().contains("datos_json_recibidos = CAST(? AS jsonb)"));
        assertTrue(sql.getValue().contains("WHERE codigo_solicitud = ?"));
    }

    @Test
    void ordenaLaListaPorFechaDeRecepcionMasRecientePrimero() {
        when(jpa.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());

        repository.listarSolicitudes(null, null, 20, 0);

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jpa).query(sql.capture(), any(RowMapper.class), any(Object[].class));
        String query = sql.getValue();
        assertTrue(query.contains("ORDER BY sf.fecha_recepcion DESC, sf.id_solicitud DESC"));
        assertFalse(query.contains("ORDER BY CASE sf.estado_solicitud"));
    }

    @Test
    void marcaComoProcesadaConElNuevoValorDelEnum() {
        when(jpa.update(anyString(), any(Object[].class))).thenReturn(1);

        repository.marcarProcesada(12);

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jpa).update(sql.capture(), org.mockito.ArgumentMatchers.eq(12));
        assertTrue(sql.getValue().contains("SET estado_solicitud = 'Procesada'::public.solicitud_ficha_estado"));
    }

    @Test
    void actualizaSoloUsuarioYComparaRevisionEsperada() {
        when(jpa.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());

        repository.actualizarUsuarioPreparacion(12, 4, "{\"cargo\":\"Analista\"}");

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        verify(jpa).query(sql.capture(), any(RowMapper.class), args.capture());
        assertTrue(sql.getValue().contains("jsonb_set(COALESCE(datos_json_preparacion"));
        assertTrue(sql.getValue().contains("'{usuario}'"));
        assertTrue(sql.getValue().contains("'{revision}'"));
        assertTrue(sql.getValue().contains("COALESCE((datos_json_preparacion->>'revision')::integer, 0) = ?"));
        assertTrue(sql.getValue().contains("WHEN estado_solicitud = 'Recibida'::public.solicitud_ficha_estado"));
        assertTrue(sql.getValue().contains("THEN 'Pendiente'::public.solicitud_ficha_estado"));
        assertTrue(sql.getValue().contains("RETURNING datos_json_preparacion::text, estado_solicitud::text"));
        assertTrue(sql.getValue().contains("estado_solicitud NOT IN"));
        org.junit.jupiter.api.Assertions.assertArrayEquals(
                new Object[] {"{\"cargo\":\"Analista\"}", 5, 12, 4}, args.getValue());
    }

    @Test
    void guardadoCompletoTambienEsCondicionalALaRevision() {
        when(jpa.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());

        repository.actualizarPreparacion(12, 4, "{\"schemaVersion\":1,\"revision\":4}");

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        verify(jpa).query(sql.capture(), any(RowMapper.class), args.capture());
        assertTrue(sql.getValue().contains("AND COALESCE((datos_json_preparacion->>'revision')::integer, 0) = ?"));
        assertTrue(sql.getValue().contains("WHEN estado_solicitud = 'Recibida'::public.solicitud_ficha_estado"));
        assertTrue(sql.getValue().contains("RETURNING datos_json_preparacion::text, estado_solicitud::text"));
        org.junit.jupiter.api.Assertions.assertArrayEquals(
                new Object[] {"{\"schemaVersion\":1,\"revision\":4}", 5, 12, 4}, args.getValue());
    }

    @Test
    void consultaSnapshotSoloDeLaAuditoriaDeAprobacionMasReciente() {
        when(jpa.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());

        repository.buscarSnapshotAprobacion(12);

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jpa).query(sql.capture(), any(RowMapper.class), org.mockito.ArgumentMatchers.eq(12));
        assertTrue(sql.getValue().contains("FROM public.auditoria_ficha"));
        assertTrue(sql.getValue().contains("LEFT JOIN public.funcionario"));
        assertTrue(sql.getValue().contains("a.id_funcionario_ti_registro"));
        assertTrue(sql.getValue().contains("a.fecha_procesamiento"));
        assertTrue(sql.getValue().contains("WHERE a.id_solicitud = ?"));
        assertTrue(sql.getValue().contains("Aprobacion_Habilitacion"));
        assertTrue(sql.getValue().contains("ORDER BY a.fecha_procesamiento DESC, a.id_auditoria DESC"));
    }
}
