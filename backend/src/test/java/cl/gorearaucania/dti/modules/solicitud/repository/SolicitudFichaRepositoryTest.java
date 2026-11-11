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
}
