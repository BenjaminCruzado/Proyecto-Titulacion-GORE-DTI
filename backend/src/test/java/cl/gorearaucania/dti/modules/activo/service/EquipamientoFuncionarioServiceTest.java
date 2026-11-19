package cl.gorearaucania.dti.modules.activo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import cl.gorearaucania.dti.modules.activo.repository.ActivoEquipamientoRepository;
import cl.gorearaucania.dti.modules.activo.repository.ActivoEquipamientoRepository.ActivoAsignadoRow;
import cl.gorearaucania.dti.modules.activo.repository.ActivoEquipamientoRepository.InterfazRedRow;
import cl.gorearaucania.dti.modules.funcionario.repository.FuncionarioRepository;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class EquipamientoFuncionarioServiceTest {
    private static final int FUNCIONARIO_ID = 29;
    @Mock private FuncionarioRepository funcionarioRepository;
    @Mock private ActivoEquipamientoRepository activoRepository;
    private EquipamientoFuncionarioService service;

    @BeforeEach
    void setUp() { service = new EquipamientoFuncionarioService(funcionarioRepository, activoRepository); }

    @Test
    void separaEquiposPrincipalesYAccesoriosEnLaRespuesta() {
        when(funcionarioRepository.existsById(FUNCIONARIO_ID)).thenReturn(true);
        when(activoRepository.listarAsignacionesVigentes(FUNCIONARIO_ID)).thenReturn(List.of(
                activo(1, "Principal", "Asignado", true, true),
                activo(2, "Accesorio", "Disponible", false, false)));
        when(activoRepository.listarInterfaces(List.of(1, 2))).thenReturn(List.of());
        when(activoRepository.contarPendientesRevision(FUNCIONARIO_ID)).thenReturn(0L);

        var result = service.obtener(FUNCIONARIO_ID);

        assertEquals(1, result.equiposPrincipales().size());
        assertEquals(1, result.accesorios().size());
        assertEquals("Accesorio", result.accesorios().getFirst().categoria());
    }

    @Test
    void devuelveListasVaciasCuandoNoHayActivosVigentes() {
        when(funcionarioRepository.existsById(FUNCIONARIO_ID)).thenReturn(true);
        when(activoRepository.listarAsignacionesVigentes(FUNCIONARIO_ID)).thenReturn(List.of());
        when(activoRepository.listarInterfaces(List.of())).thenReturn(List.of());
        when(activoRepository.contarPendientesRevision(FUNCIONARIO_ID)).thenReturn(0L);

        var result = service.obtener(FUNCIONARIO_ID);

        assertEquals(List.of(), result.equiposPrincipales());
        assertEquals(List.of(), result.accesorios());
        assertEquals(0, result.registrosPendientesRevision());
    }

    @Test
    void reportaAsignacionesPendientesSinIncluirlasComoActivosActuales() {
        when(funcionarioRepository.existsById(FUNCIONARIO_ID)).thenReturn(true);
        when(activoRepository.listarAsignacionesVigentes(FUNCIONARIO_ID)).thenReturn(List.of());
        when(activoRepository.listarInterfaces(List.of())).thenReturn(List.of());
        when(activoRepository.contarPendientesRevision(FUNCIONARIO_ID)).thenReturn(3L);

        var result = service.obtener(FUNCIONARIO_ID);

        assertEquals(0, result.equiposPrincipales().size() + result.accesorios().size());
        assertEquals(3, result.registrosPendientesRevision());
    }

    @Test
    void devuelveUnActivoUnaVezAunqueTengaVariasInterfaces() {
        when(funcionarioRepository.existsById(FUNCIONARIO_ID)).thenReturn(true);
        when(activoRepository.listarAsignacionesVigentes(FUNCIONARIO_ID)).thenReturn(List.of(
                activo(5, "Principal", "En Bodega", true, true)));
        when(activoRepository.listarInterfaces(List.of(5))).thenReturn(List.of(
                new InterfazRedRow(5, "Ethernet", "02:00:00:00:00:01", "192.0.2.1"),
                new InterfazRedRow(5, "Wi-Fi", null, null)));
        when(activoRepository.contarPendientesRevision(FUNCIONARIO_ID)).thenReturn(0L);

        var result = service.obtener(FUNCIONARIO_ID);

        assertEquals(1, result.equiposPrincipales().size());
        assertEquals(2, result.equiposPrincipales().getFirst().interfacesRed().size());
        assertEquals("En Bodega", result.equiposPrincipales().getFirst().estadoOperativo());
    }

    @Test
    void conservaActivoSinDetalleDeComputador() {
        when(funcionarioRepository.existsById(FUNCIONARIO_ID)).thenReturn(true);
        when(activoRepository.listarAsignacionesVigentes(FUNCIONARIO_ID)).thenReturn(List.of(
                activo(6, "Principal", "Asignado", true, false)));
        when(activoRepository.listarInterfaces(List.of(6))).thenReturn(List.of());
        when(activoRepository.contarPendientesRevision(FUNCIONARIO_ID)).thenReturn(0L);

        var result = service.obtener(FUNCIONARIO_ID);

        assertEquals(1, result.equiposPrincipales().size());
        assertNull(result.equiposPrincipales().getFirst().detalleComputador());
        assertEquals("Serie-6", result.equiposPrincipales().getFirst().numeroSerie());
    }

    @Test
    void conservaDetalleTecnicoParcialSinInventarUnidadesDeAlmacenamiento() {
        when(funcionarioRepository.existsById(FUNCIONARIO_ID)).thenReturn(true);
        when(activoRepository.listarAsignacionesVigentes(FUNCIONARIO_ID)).thenReturn(List.of(
                new ActivoAsignadoRow(1, OffsetDateTime.parse("2026-01-01T09:00:00-03:00"),
                        7, null, "Equipo", true, "Principal", "Marca", "Modelo", null,
                        "Asignado", LocalDate.parse("2025-01-01"), null,
                        "Intel", "Core i7", "13700K", true, 8, 256, null, null, null)));
        when(activoRepository.listarInterfaces(List.of(7))).thenReturn(List.of());
        when(activoRepository.contarPendientesRevision(FUNCIONARIO_ID)).thenReturn(0L);

        var detalle = service.obtener(FUNCIONARIO_ID).equiposPrincipales().getFirst().detalleComputador();

        assertEquals(8, detalle.memoriaRamGb());
        assertEquals(256, detalle.almacenamientoDisco());
        assertEquals("Intel", detalle.marcaProcesador());
        assertEquals("Core i7", detalle.modeloFamiliaProcesador());
        assertEquals("13700K", detalle.modeloEspecificoProcesador());
        assertNull(detalle.sistemaOperativo());
    }

    @Test
    void conservaFamiliaCuandoElModeloEspecificoEsNulo() {
        when(funcionarioRepository.existsById(FUNCIONARIO_ID)).thenReturn(true);
        when(activoRepository.listarAsignacionesVigentes(FUNCIONARIO_ID)).thenReturn(List.of(
                new ActivoAsignadoRow(1, OffsetDateTime.parse("2026-01-01T09:00:00-03:00"),
                        7, null, "Equipo", true, "Principal", "Marca", "Modelo", null,
                        "Asignado", LocalDate.parse("2025-01-01"), null,
                        "Intel", "Core i7", null, true, 8, 256, null, null, null)));
        when(activoRepository.listarInterfaces(List.of(7))).thenReturn(List.of());
        when(activoRepository.contarPendientesRevision(FUNCIONARIO_ID)).thenReturn(0L);

        var detalle = service.obtener(FUNCIONARIO_ID).equiposPrincipales().getFirst().detalleComputador();

        assertEquals("Core i7", detalle.modeloFamiliaProcesador());
        assertNull(detalle.modeloEspecificoProcesador());
    }

    @Test
    void utilizaCustodiaVigenteComoFiltroYNoDeduceEstadoOperativo() {
        when(funcionarioRepository.existsById(FUNCIONARIO_ID)).thenReturn(true);
        when(activoRepository.listarAsignacionesVigentes(FUNCIONARIO_ID)).thenReturn(List.of(
                activo(8, "Principal", "Disponible", true, false)));
        when(activoRepository.listarInterfaces(List.of(8))).thenReturn(List.of());
        when(activoRepository.contarPendientesRevision(FUNCIONARIO_ID)).thenReturn(0L);

        var result = service.obtener(FUNCIONARIO_ID);

        verify(activoRepository).listarAsignacionesVigentes(FUNCIONARIO_ID);
        assertEquals("Disponible", result.equiposPrincipales().getFirst().estadoOperativo());
    }

    @Test
    void funcionarioInexistenteDevuelve404AntesDeConsultarAsignaciones() {
        when(funcionarioRepository.existsById(999)).thenReturn(false);

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.obtener(999));

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
    }

    @Test
    void identificadorInvalidoDevuelve400() {
        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.obtener(0));

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
    }

    private static ActivoAsignadoRow activo(int id, String categoria, String estadoOperativo,
                                             boolean requiereDetalle, boolean tieneDetalle) {
        return new ActivoAsignadoRow(id, OffsetDateTime.parse("2026-01-01T09:00:00-03:00"),
                id, "Visual-" + id, "Tipo equipo", requiereDetalle, categoria, "Marca", "Modelo",
                "Serie-" + id, estadoOperativo, LocalDate.parse("2025-01-01"), null,
                tieneDetalle ? "Procesador" : null, tieneDetalle ? "Familia" : null,
                tieneDetalle ? "Modelo específico" : null, tieneDetalle,
                tieneDetalle ? 16 : null, tieneDetalle ? 512 : null, null, null, null);
    }
}
