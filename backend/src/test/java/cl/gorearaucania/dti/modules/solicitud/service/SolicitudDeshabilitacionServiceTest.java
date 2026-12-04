package cl.gorearaucania.dti.modules.solicitud.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import cl.gorearaucania.dti.modules.activo.service.AsignacionService;
import cl.gorearaucania.dti.modules.activo.service.HistorialActivoService;
import cl.gorearaucania.dti.modules.solicitud.repository.SolicitudDeshabilitacionRepository;
import cl.gorearaucania.dti.modules.solicitud.repository.SolicitudDeshabilitacionChecklistRepository;
import cl.gorearaucania.dti.modules.solicitud.repository.SolicitudDeshabilitacionChecklistRepository.Tarea;
import cl.gorearaucania.dti.modules.solicitud.repository.SolicitudDeshabilitacionRepository.*;
import cl.gorearaucania.dti.security.AuthRepository;
import cl.gorearaucania.dti.security.FuncionarioPrincipal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.ArrayList;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.ObjectMapper;

@ExtendWith(MockitoExtension.class)
class SolicitudDeshabilitacionServiceTest {
    private static final int ID=12;
    @Mock private SolicitudDeshabilitacionRepository repository;
    @Mock private AsignacionService asignaciones;
    @Mock private AuthRepository auth;
    @Mock private SolicitudDeshabilitacionChecklistRepository checklistRepository;
    @Mock private HistorialActivoService historialActivo;
    private SolicitudDeshabilitacionService service;

    @BeforeEach void setup() {
        var principal=new FuncionarioPrincipal(47,"actor@gore.cl","Actor","PersonalDTI","hash");
        var context=org.springframework.security.core.context.SecurityContextHolder.createEmptyContext();
        context.setAuthentication(org.springframework.security.authentication.UsernamePasswordAuthenticationToken.authenticated(
                principal,null,principal.getAuthorities()));
        org.springframework.security.core.context.SecurityContextHolder.setContext(context);
        service=new SolicitudDeshabilitacionService(repository,asignaciones,auth,new ObjectMapper(),checklistRepository,historialActivo);
    }

    @Test void verificaRutNormalizadoNombreYNoUsaCorreoPersonalComoInstitucional() {
        fixture("{\"usuario\":{\"rut\":\"12.345.678-5\",\"nombre\":\"Jose Perez\",\"correoPersonal\":\"otro@personal.cl\"},\"solicitante\":{}}","Activo",1);
        var result=service.vistaPrevia(ID);
        assertTrue(result.identidadVerificada());
        assertTrue(result.puedeEjecutar());
        assertEquals("José Pérez",result.identidad().nombreRegistrado());
        verify(repository).buscarFuncionarioPorRut("12345678-5",false);
    }

    @Test void rutInvalidoBloqueaSinBuscarFuncionario() {
        fixture("{\"usuario\":{\"rut\":\"11.111.111-0\",\"nombre\":\"José Pérez\"}}","Activo",0);
        var result=service.vistaPrevia(ID);
        assertFalse(result.identidadVerificada());
        assertFalse(result.puedeEjecutar());
        assertTrue(result.bloqueos().stream().anyMatch(text->text.contains("RUT")));
        verify(repository,never()).buscarFuncionarioPorRut(anyString(),anyBoolean());
    }

    @ParameterizedTest
    @ValueSource(strings={"99.000.011-5","99000011-5","990000115"})
    void aceptaFormatosRutValidosSinCambiarLaBusquedaExacta(String rut) {
        String json="{\"usuario\":{\"rut\":\""+rut+"\",\"nombre\":\"José Pérez\"}}";
        when(repository.buscarSolicitud(ID,false)).thenReturn(Optional.of(new SolicitudRow(ID,"ACC-TEST","Deshabilitacion","Pendiente",
                OffsetDateTime.parse("2026-12-01T10:00:00Z"),json)));
        when(repository.contarRutNormalizado("990000115")).thenReturn(1);
        when(repository.buscarFuncionarioPorRut("99000011-5",false))
                .thenReturn(List.of(new FuncionarioRow(7,"99.000.011-5","José Pérez","jperez@gore.cl","DTI","Profesional","Activo")));

        var result=service.vistaPrevia(ID);

        assertTrue(result.identidadVerificada(),rut);
        verify(repository).buscarFuncionarioPorRut("99000011-5",false);
    }

    @Test void normalizaKMinusculaYValidaSuDigitoVerificador() {
        String json="{\"usuario\":{\"rut\":\"1.000.005-k\",\"nombre\":\"José Pérez\"}}";
        lenient().when(repository.buscarSolicitud(ID,false)).thenReturn(Optional.of(new SolicitudRow(ID,"ACC-TEST","Deshabilitacion","Pendiente",
                OffsetDateTime.parse("2026-12-01T10:00:00Z"),json)));
        when(repository.contarRutNormalizado("1000005K")).thenReturn(1);
        when(repository.buscarFuncionarioPorRut("1000005-K",false))
                .thenReturn(List.of(new FuncionarioRow(7,"1000005-K","José Pérez","jperez@gore.cl","DTI","Profesional","Activo")));

        var result=service.vistaPrevia(ID);

        assertTrue(result.identidadVerificada());
        verify(repository).buscarFuncionarioPorRut("1000005-K",false);
    }

    @ParameterizedTest
    @ValueSource(strings={"X99.000.011-5","99.000.0115","990.00011-5","99.000.011-4","99/000/011-5","99.000.011-K"})
    void rechazaRutMalformadoODigitoVerificadorIncorrecto(String rut) {
        fixture("{\"usuario\":{\"rut\":\""+rut+"\",\"nombre\":\"José Pérez\"}}","Activo",0);

        var result=service.vistaPrevia(ID);

        assertFalse(result.identidadVerificada(),rut);
        assertTrue(result.bloqueos().stream().anyMatch(text->text.contains("RUT")),rut);
        verify(repository,never()).buscarFuncionarioPorRut(anyString(),anyBoolean());
    }

    @Test void usaFuncionarioAlternativoCuandoUsuarioExisteSinRut() {
        fixture("{\"usuario\":{},\"funcionario\":{\"rut\":\"12345678-5\",\"nombre\":\"José Pérez\"}}","Activo",1);

        var result=service.vistaPrevia(ID);

        assertTrue(result.identidadVerificada());
        verify(repository).buscarFuncionarioPorRut("12345678-5",false);
    }

    @Test void duplicadosNormalizadosBloquean() {
        fixture("{\"usuario\":{\"rut\":\"123456785\",\"nombre\":\"José Pérez\"}}","Activo",2);
        when(repository.buscarFuncionarioPorRut("12345678-5",false)).thenReturn(List.of(funcionario("Activo"),funcionario("Activo")));
        var result=service.vistaPrevia(ID);
        assertFalse(result.identidadVerificada());
        assertTrue(result.bloqueos().stream().anyMatch(text->text.contains("más de un funcionario")));
    }

    @Test void nombreInconsistenteBloqueaAunqueRutSeaUnico() {
        fixture("{\"usuario\":{\"rut\":\"12345678-5\",\"nombre\":\"Otra Persona\"}}","Activo",1);
        var result=service.vistaPrevia(ID);
        assertFalse(result.puedeEjecutar());
        assertTrue(result.bloqueos().stream().anyMatch(text->text.contains("nombre recibido")));
    }

    @Test void estadoPendienteODesactivadoBloqueaOperacion() {
        fixture("{\"usuario\":{\"rut\":\"12345678-5\",\"nombre\":\"José Pérez\"}}","Pendiente",1);
        var result=service.vistaPrevia(ID);
        assertTrue(result.identidadVerificada());
        assertFalse(result.puedeEjecutar());
        assertTrue(result.bloqueos().stream().anyMatch(text->text.contains("estado operativo")));
    }

    @Test void ejecutaSoloLaHuellaRevisadaYPersisteAuditoriaDentroDelFlujo() {
        fixture("{\"usuario\":{\"rut\":\"12345678-5\",\"nombre\":\"José Pérez\"},\"observaciones\":\"nota\"}","Activo",1);
        when(repository.buscarSolicitud(ID,true)).thenReturn(Optional.of(new SolicitudRow(ID,"ACC-TEST","Deshabilitacion","Pendiente",
                OffsetDateTime.parse("2026-12-01T10:00:00Z"),"{\"usuario\":{\"rut\":\"12345678-5\",\"nombre\":\"José Pérez\"},\"observaciones\":\"nota\"}")));
        lenient().when(repository.buscarFuncionarioPorRut("12345678-5",true)).thenReturn(List.of(funcionario("Activo")));
        when(repository.deshabilitarAccesos(7,47)).thenReturn(0);
        when(repository.deshabilitarGrupos(7)).thenReturn(0);
        when(repository.devolverEstadoOperativo(7,47)).thenReturn(1);
        when(repository.insertarAuditoria(eq(ID),eq(7),eq(47),anyString()))
                .thenReturn(new SolicitudDeshabilitacionRepository.AuditoriaRow(91,OffsetDateTime.parse("2026-12-01T10:01:00Z")));
        when(repository.marcarProcesada(ID)).thenReturn(1);
        String emptyHash="e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855";
        when(checklistRepository.cabecera(eq(ID),eq(true))).thenReturn(Optional.of(new SolicitudDeshabilitacionChecklistRepository.Cabecera(0,"0".repeat(64))));
        when(checklistRepository.cabecera(eq(ID),eq(false))).thenReturn(Optional.of(new SolicitudDeshabilitacionChecklistRepository.Cabecera(1,emptyHash)));
        when(checklistRepository.tareas(eq(ID),anyBoolean())).thenReturn(new ArrayList<>());
        var previa=service.vistaPrevia(ID);

        var result=service.ejecutar(ID,new cl.gorearaucania.dti.modules.solicitud.dto.SolicitudDeshabilitacionDtos.EjecucionRequest(previa.snapshotToken(),1L,emptyHash));

        assertEquals("Desactivado",result.estadoNuevo());
        assertEquals(91,result.idAuditoria());
        verify(auth).invalidarCodigos(7);
        verify(repository).deshabilitarAccesos(7,47);
        verify(repository).deshabilitarGrupos(7);
        verify(repository).marcarProcesada(ID);
    }

    @Test void checklistExponeTipoModeloYSerieDesdeElSnapshotDelActivo() {
        fixture("{\"usuario\":{\"rut\":\"12345678-5\",\"nombre\":\"José Pérez\"}}", "Activo", 1);
        when(repository.listarActivosFuncionario(7, true)).thenReturn(List.of(new ActivoRow(30, 17, "1321321",
                "All in One", "Dell", "Latitude 5440", "1321313", "Asignado", null, "Vigente", 1, false)));
        when(checklistRepository.cabecera(eq(ID), eq(true))).thenReturn(Optional.of(
                new SolicitudDeshabilitacionChecklistRepository.Cabecera(0, "0".repeat(64))));
        when(checklistRepository.cabecera(eq(ID), eq(false))).thenReturn(Optional.of(
                new SolicitudDeshabilitacionChecklistRepository.Cabecera(1, "1".repeat(64))));
        when(checklistRepository.tareas(eq(ID), eq(true))).thenReturn(new ArrayList<>());
        when(checklistRepository.tareas(eq(ID), eq(false))).thenReturn(List.of(new Tarea(8, "ACTIVO:30", "ACTIVO", 30,
                "Activos asignados", "1321321", "All in One · Serie 1321313", true, false, 1,
                "hash", "{\"tipo\":\"All in One\",\"modelo\":\"Latitude 5440\",\"serie\":\"1321313\"}",
                null, null, null, "All in One", "Latitude 5440", "1321313")));

        var result = service.checklist(ID);

        var activo = result.tareas().stream().filter(t -> "ACTIVO".equals(t.tipoRelacion())).findFirst().orElseThrow();
        assertEquals("All in One", activo.tipoActivo());
        assertEquals("Latitude 5440", activo.modeloActivo());
        assertEquals("1321313", activo.numeroSerie());
    }

    private void fixture(String json,String state,int count) {
        lenient().when(repository.buscarSolicitud(ID,false)).thenReturn(Optional.of(new SolicitudRow(ID,"ACC-TEST","Deshabilitacion","Pendiente",
                OffsetDateTime.parse("2026-12-01T10:00:00Z"),json)));
        lenient().when(repository.buscarSolicitud(ID,true)).thenReturn(Optional.of(new SolicitudRow(ID,"ACC-TEST","Deshabilitacion","Pendiente",
                OffsetDateTime.parse("2026-12-01T10:00:00Z"),json)));
        lenient().when(repository.contarRutNormalizado(anyString())).thenReturn(count);
        if(count==1) lenient().when(repository.buscarFuncionarioPorRut("12345678-5",false)).thenReturn(List.of(funcionario(state)));
        if(count==1) lenient().when(repository.buscarFuncionarioPorRut("12345678-5",true)).thenReturn(List.of(funcionario(state)));
        lenient().when(repository.listarActivosFuncionario(anyInt(),anyBoolean())).thenReturn(List.of());
        lenient().when(repository.listarAccesosHabilitados(anyInt(),anyBoolean())).thenReturn(List.of());
        lenient().when(repository.listarGruposHabilitados(anyInt(),anyBoolean())).thenReturn(List.of());
        lenient().when(repository.listarSubordinados(anyInt(),anyBoolean())).thenReturn(List.of());
        lenient().when(repository.listarCorreccionesPendientes(anyInt(),anyBoolean())).thenReturn(List.of());
        lenient().when(repository.solicitudesRelacionadas(anyString(),eq(ID))).thenReturn(List.of());
    }
    private static FuncionarioRow funcionario(String state) {
        return new FuncionarioRow(7,"12.345.678-5","José Pérez","jperez@gore.cl","DTI","Profesional",state);
    }
}
