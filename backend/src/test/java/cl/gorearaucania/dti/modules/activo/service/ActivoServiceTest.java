package cl.gorearaucania.dti.modules.activo.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import cl.gorearaucania.dti.modules.activo.dto.ActivoDtos.*;
import cl.gorearaucania.dti.modules.activo.repository.ActivoRepository;
import cl.gorearaucania.dti.modules.activo.repository.ActivoRepository.ActivoRow;
import cl.gorearaucania.dti.security.ActorActual;
import tools.jackson.databind.json.JsonMapper;
import java.time.LocalDate;
import java.sql.SQLException;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class ActivoServiceTest {
    @Mock private ActivoRepository repository;
    private ActivoService service;
    @BeforeEach void setUp(){service=new ActivoService(repository,JsonMapper.builder().build());}

    @Test void altaIndividualRegistraUnSoloEventoInicialEnLaMismaOperacion(){
        when(repository.tipo(3)).thenReturn(new TipoEquipoDto(3,"Mouse",false,"Accesorio"));
        when(repository.interfacesCatalogo()).thenReturn(List.of("Ethernet","Wi-Fi","Bluetooth"));
        when(repository.crear(any())).thenReturn(14);
        when(repository.obtener(14)).thenReturn(row(14,"Mouse","Disponible",null,"Logitech","M185",null));
        when(repository.interfaces(14)).thenReturn(List.of());
        try(MockedStatic<ActorActual> actor=mockStatic(ActorActual.class)){
            actor.when(ActorActual::idFuncionario).thenReturn(7);
            assertEquals(14,service.crear(request(3,"Accesorio","Logitech","M185",null,"ET-14",List.of())).idActivo());
            verify(repository).registrarInicial(14,7);
            verify(repository).reemplazarInterfaces(14,List.of());
        }
    }

    @Test void altaRespetaLaCategoriaElegidaParaElActivoAunqueDifieraDelPredeterminadoDelTipo(){
        when(repository.tipo(3)).thenReturn(new TipoEquipoDto(3,"Notebook",false,"Principal"));
        when(repository.interfacesCatalogo()).thenReturn(List.of("Ethernet"));
        when(repository.crear(any())).thenReturn(19);
        when(repository.obtener(19)).thenReturn(row(19,"Notebook","Disponible",null,"Dell","Latitude","SN-19","Principal"));
        when(repository.interfaces(19)).thenReturn(List.of());
        try(MockedStatic<ActorActual> actor=mockStatic(ActorActual.class)){
            actor.when(ActorActual::idFuncionario).thenReturn(7);
            service.crear(request(3,"Accesorio","Dell","Latitude","SN-19","INV-19",List.of()));
            var captor=org.mockito.ArgumentCaptor.forClass(ActivoRequest.class);
            verify(repository).crear(captor.capture());
            assertEquals("Accesorio",captor.getValue().categoriaEquipo());
        }
    }

    @Test void altaGuardaLasEspecificacionesTecnicasDelActivo(){
        var detail=new DetalleRequest(6,16,512,"Windows","11","Defender");
        when(repository.tipo(3)).thenReturn(new TipoEquipoDto(3,"Notebook",true,"Principal"));
        when(repository.existeNumeroSerie("Dell","SN-31",null)).thenReturn(false);
        when(repository.interfacesCatalogo()).thenReturn(List.of("Ethernet"));
        when(repository.crear(any())).thenReturn(31);
        when(repository.obtener(31)).thenReturn(row(31,"Notebook","Disponible",null,"Dell","Latitude","SN-31","Principal"));
        when(repository.interfaces(31)).thenReturn(List.of());
        var request=new ActivoRequest(3,"Principal","Dell","Latitude","SN-31","INV-31",LocalDate.of(2026,1,1),
                detail,List.of(),"Registro de prueba",null);
        try(MockedStatic<ActorActual> actor=mockStatic(ActorActual.class)){
            actor.when(ActorActual::idFuncionario).thenReturn(7);
            service.crear(request);
            verify(repository).guardarDetalle(31,detail);
        }
    }

    @Test void edicionGuardaLasEspecificacionesTecnicasActualizadas(){
        var before=row(14,"Notebook","Disponible",null,"Dell","Latitude","SN-14","Principal");
        var detail=new DetalleRequest(8,32,1024,"Ubuntu","24.04","ClamAV");
        when(repository.bloquear(14)).thenReturn(before);
        when(repository.asignacionesVigentes(14)).thenReturn(0);
        when(repository.tipo(3)).thenReturn(new TipoEquipoDto(3,"Notebook",true,"Principal"));
        when(repository.existeNumeroSerie("Dell","SN-14",14)).thenReturn(false);
        when(repository.interfacesCatalogo()).thenReturn(List.of("Ethernet"));
        when(repository.interfaces(14)).thenReturn(List.of());
        when(repository.obtener(14)).thenReturn(before);
        var request=new ActivoRequest(3,"Principal","Dell","Latitude","SN-14","ET-14",LocalDate.of(2025,1,1),
                detail,List.of(),"Actualización técnica",null);

        service.editar(14,request);

        var captor=org.mockito.ArgumentCaptor.forClass(ActivoRequest.class);
        verify(repository).actualizar(eq(14),captor.capture());
        assertEquals(detail,captor.getValue().detalleComputador());
        verify(repository).guardarDetalle(14,detail);
    }

    @Test void edicionTecnicaDetectaValoresYGeneraUnEventoConTodosLosCambios(){
        var before=row(14,"Mouse","Disponible",null,"Logitech","M185",null);
        var after=row(14,"Mouse","Disponible",null,"Logitech","M185 Gen2",null);
        when(repository.bloquear(14)).thenReturn(before);when(repository.asignacionesVigentes(14)).thenReturn(0);
        when(repository.tipo(3)).thenReturn(new TipoEquipoDto(3,"Mouse",false,"Accesorio"));
        when(repository.interfacesCatalogo()).thenReturn(List.of("Ethernet"));
        when(repository.interfaces(14)).thenReturn(List.of());when(repository.obtener(14)).thenReturn(after);
        try(MockedStatic<ActorActual> actor=mockStatic(ActorActual.class)){
            actor.when(ActorActual::idFuncionario).thenReturn(7);
            service.editar(14,request(3,"Accesorio","Logitech","M185 Gen2",null,"ET-14",List.of()));
            verify(repository).registrarHistorial(eq(14),eq(7),isNull(),isNull(),contains("M185"));
            verify(repository,times(1)).registrarHistorial(eq(14),eq(7),any(),any(),anyString());
        }
    }

    @Test void edicionRespetaLaCategoriaIndividualAunqueElTipoSugieraOtra(){
        var before=row(14,"Notebook","Disponible",null,"Dell","Latitude","SN-14","Accesorio");
        var after=row(14,"Notebook","Disponible",null,"Dell","Latitude","SN-14","Principal");
        when(repository.bloquear(14)).thenReturn(before);when(repository.asignacionesVigentes(14)).thenReturn(0);
        when(repository.tipo(3)).thenReturn(new TipoEquipoDto(3,"Notebook",false,"Accesorio"));
        when(repository.interfacesCatalogo()).thenReturn(List.of("Ethernet"));
        when(repository.interfaces(14)).thenReturn(List.of());when(repository.obtener(14)).thenReturn(after);
        try(MockedStatic<ActorActual> actor=mockStatic(ActorActual.class)){
            actor.when(ActorActual::idFuncionario).thenReturn(7);
            service.editar(14,request(3,"Principal","Dell","Latitude","SN-14","ET-14",List.of()));
            var captor=org.mockito.ArgumentCaptor.forClass(ActivoRequest.class);
            verify(repository).actualizar(eq(14),captor.capture());
            assertEquals("Principal",captor.getValue().categoriaEquipo());
        }
    }

    @Test void guardarSinCambiosNoCreaEventoTecnico(){
        var same=row(14,"Mouse","Disponible",null,"Logitech","M185",null);
        when(repository.bloquear(14)).thenReturn(same);when(repository.asignacionesVigentes(14)).thenReturn(0);
        when(repository.tipo(3)).thenReturn(new TipoEquipoDto(3,"Mouse",false,"Accesorio"));
        when(repository.interfacesCatalogo()).thenReturn(List.of("Ethernet"));when(repository.interfaces(14)).thenReturn(List.of());when(repository.obtener(14)).thenReturn(same);
        service.editar(14,request(3,"Accesorio","Logitech","M185",null,"ET-14",List.of()));
        verify(repository,never()).registrarHistorial(anyInt(),anyInt(),anyString());
    }

    @Test void modificacionDeInterfacesSeIncluyeEnElUnicoEventoTecnico(){
        var same=row(14,"Mouse","Disponible",null,"Logitech","M185","SER-14","Principal");
        var after=row(14,"Mouse","Disponible",null,"Logitech","M185","SER-14","Principal");
        var current=new InterfazDto(8,"Ethernet","aa:bb:cc:dd:ee:ff","10.0.0.8");
        var requestInterface=new InterfazRequest(8,"Wi-Fi","aa:bb:cc:dd:ee:ff","10.0.0.9");
        when(repository.bloquear(14)).thenReturn(same);when(repository.asignacionesVigentes(14)).thenReturn(0);
        when(repository.tipo(3)).thenReturn(new TipoEquipoDto(3,"Notebook",false,"Principal"));when(repository.interfacesCatalogo()).thenReturn(List.of("Ethernet","Wi-Fi"));
        when(repository.interfaces(14)).thenReturn(List.of(current),List.of(new InterfazDto(8,"Wi-Fi","aa:bb:cc:dd:ee:ff","10.0.0.9")));
        when(repository.obtener(14)).thenReturn(after);
        try(MockedStatic<ActorActual> actor=mockStatic(ActorActual.class)){
            actor.when(ActorActual::idFuncionario).thenReturn(7);
            service.editar(14,request(3,"Principal","Logitech","M185","SER-14","ET-14",List.of(requestInterface)));
            verify(repository).registrarHistorial(eq(14),eq(7),isNull(),isNull(),contains("interfacesRed"));
            verify(repository,times(1)).registrarHistorial(eq(14),eq(7),any(),any(),anyString());
        }
    }

    @Test void bloqueaEdicionDeActivoDadoDeBajaSinEscrituras(){
        when(repository.bloquear(14)).thenReturn(row(14,"Mouse","Dado de Baja",null,"Logitech","M185",null));
        assertEquals(HttpStatus.CONFLICT,assertThrows(ResponseStatusException.class,()->service.editar(14,request(3,"Accesorio","Logitech","M185",null,"ET-14",List.of()))).getStatusCode());
        verify(repository,never()).actualizar(anyInt(),any());verify(repository,never()).registrarHistorial(anyInt(),anyInt(),anyString());
    }

    @Test void serialDuplicadoSeRechazaAntesDeEscritura(){
        when(repository.tipo(3)).thenReturn(new TipoEquipoDto(3,"Notebook",true,"Principal"));when(repository.existeNumeroSerie("Marca","SN-1",null)).thenReturn(true);
        var req=new ActivoRequest(3,"Principal","Marca","Modelo","SN-1",null,LocalDate.now(),new DetalleRequest(2,8,256,null,null,null),List.of(),null,null);
        assertEquals(HttpStatus.CONFLICT,assertThrows(ResponseStatusException.class,()->service.crear(req)).getStatusCode());
        verify(repository,never()).crear(any());
    }

    @Test void serialDuplicadaSeRechazaEnLaMismaMarcaAunqueCambienModeloOTipo(){
        when(repository.tipo(9)).thenReturn(new TipoEquipoDto(9,"Monitor",false,"Accesorio"));
        when(repository.existeNumeroSerie("Lenovo","ABC123",null)).thenReturn(true);
        var request=request(9,"Accesorio","Lenovo","ThinkVision", "ABC123", "INV-9",List.of());
        var error=assertThrows(ResponseStatusException.class,()->service.crear(request));
        assertEquals(HttpStatus.CONFLICT,error.getStatusCode());assertTrue(error.getReason().contains("marca y número de serie"));
        verify(repository,never()).crear(any());
    }

    @Test void mismoSerialEnOtraMarcaEsValido(){
        when(repository.tipo(3)).thenReturn(new TipoEquipoDto(3,"Mouse",false,"Accesorio"));
        when(repository.existeNumeroSerie("HP","ABC123",null)).thenReturn(false);
        when(repository.interfacesCatalogo()).thenReturn(List.of("Ethernet"));when(repository.crear(any())).thenReturn(27);
        when(repository.obtener(27)).thenReturn(row(27,"Mouse","Disponible",null,"HP","M185","ABC123"));when(repository.interfaces(27)).thenReturn(List.of());
        try(MockedStatic<ActorActual> actor=mockStatic(ActorActual.class)){
            actor.when(ActorActual::idFuncionario).thenReturn(7);
            assertEquals(27,service.crear(request(3,"Accesorio","HP","M185","ABC123","INV-27",List.of())).idActivo());
            verify(repository).crear(any());
        }
    }

    @Test void edicionExcluyeElActivoActualAlComprobarSuPropiaSerie(){
        var same=row(14,"Mouse","Disponible",null,"Lenovo","M185","ABC123");
        when(repository.bloquear(14)).thenReturn(same);when(repository.asignacionesVigentes(14)).thenReturn(0);
        when(repository.tipo(3)).thenReturn(new TipoEquipoDto(3,"Mouse",false,"Accesorio"));when(repository.interfacesCatalogo()).thenReturn(List.of("Ethernet"));
        when(repository.existeNumeroSerie("Lenovo","ABC123",14)).thenReturn(false);
        when(repository.interfaces(14)).thenReturn(List.of());when(repository.obtener(14)).thenReturn(same);
        service.editar(14,request(3,"Accesorio","Lenovo","M185","ABC123","ET-14",List.of()));
        verify(repository).existeNumeroSerie("Lenovo","ABC123",14);
        verify(repository,never()).registrarHistorial(anyInt(),anyInt(),anyString());
    }

    @Test void cambiarMarcaCompruebaLaSerieContraLaMarcaNueva(){
        var before=row(14,"Mouse","Disponible",null,"Lenovo","M185","ABC123");
        when(repository.bloquear(14)).thenReturn(before);when(repository.asignacionesVigentes(14)).thenReturn(0);
        when(repository.tipo(3)).thenReturn(new TipoEquipoDto(3,"Mouse",false,"Accesorio"));
        when(repository.existeNumeroSerie("HP","ABC123",14)).thenReturn(true);
        var error=assertThrows(ResponseStatusException.class,()->service.editar(14,request(3,"Accesorio","HP","M185","ABC123","ET-14",List.of())));
        assertEquals(HttpStatus.CONFLICT,error.getStatusCode());verify(repository,never()).actualizar(anyInt(),any());
    }

    @Test void consultaDeDisponibilidadRespetaLaMarcaYLaExclusionEnEdicion(){
        when(repository.existeNumeroSerie("HP","ABC123",42)).thenReturn(false);
        assertTrue(service.serieDisponible(" HP "," ABC123 ",42));
        verify(repository).existeNumeroSerie("HP","ABC123",42);
    }

    @Test void colisionUnicaEnBaseDevuelveConflictoEspecificoDeMarcaYSerie(){
        when(repository.tipo(3)).thenReturn(new TipoEquipoDto(3,"Mouse",false,"Accesorio"));
        when(repository.existeNumeroSerie("Lenovo","ABC123",null)).thenReturn(false);
        when(repository.interfacesCatalogo()).thenReturn(List.of("Ethernet"));
        when(repository.crear(any())).thenThrow(new org.springframework.dao.DataIntegrityViolationException("unique violation",
                new SQLException("duplicate key violates uq_activo_marca_numero_serie_no_nulo", "23505")));
        var error=assertThrows(ResponseStatusException.class,()->service.crear(request(3,"Accesorio","Lenovo","M185","ABC123","INV-1",List.of())));
        assertEquals(HttpStatus.CONFLICT,error.getStatusCode());assertTrue(error.getReason().contains("marca y número de serie"));
    }

    @Test void accesorioPuedeMantenerLaSerieOpcional(){
        when(repository.tipo(3)).thenReturn(new TipoEquipoDto(3,"Mouse",false,"Accesorio"));when(repository.interfacesCatalogo()).thenReturn(List.of("Ethernet"));
        when(repository.crear(any())).thenReturn(28);when(repository.obtener(28)).thenReturn(row(28,"Mouse","Disponible",null,"Logitech","M185",null));when(repository.interfaces(28)).thenReturn(List.of());
        try(MockedStatic<ActorActual> actor=mockStatic(ActorActual.class)){
            actor.when(ActorActual::idFuncionario).thenReturn(7);
            assertNull(service.crear(request(3,"Accesorio","Logitech","M185",null,"INV-28",List.of())).numeroSerie());
            verify(repository,never()).existeNumeroSerie(anyString(),anyString(),any());
        }
    }

    @Test void accesorioConInterfacesSeRechazaAntesDeInsertar(){
        when(repository.tipo(3)).thenReturn(new TipoEquipoDto(3,"Mouse",false,"Accesorio"));
        var req=request(3,"Accesorio","Logitech","M185",null,"ET-14",List.of(new InterfazRequest(null,"Ethernet","AA:BB:CC:DD:EE:FF",null)));
        var error=assertThrows(ResponseStatusException.class,()->service.crear(req));
        assertEquals(HttpStatus.BAD_REQUEST,error.getStatusCode());
        verify(repository,never()).crear(any());verify(repository,never()).reemplazarInterfaces(anyInt(),anyList());
    }

    @Test void altaTipoGuardaElIndicadorDeDetallePcYDevuelveElRegistroDeCatalogo(){
        var tablet=new TipoEquipoDto(25,"Tablet",false,"Accesorio");
        when(repository.existeTipoIgnoreCase("Tablet" )).thenReturn(false);when(repository.crearTipo("Tablet",false,"Accesorio")).thenReturn(tablet);
        assertEquals(tablet,service.crearTipo(new TipoEquipoRequest(" Tablet ",false,"Accesorio")));
        verify(repository).crearTipo("Tablet",false,"Accesorio");
    }

    @Test void altaProcesadorReutilizaElCatalogoExistenteYDevuelveElIdSeleccionable(){
        when(repository.existeFamiliaProcesadorIgnoreCase("Core Ultra 7")).thenReturn(false);
        when(repository.crearProcesador("Intel","Core Ultra 7","155H")).thenReturn(new ProcesadorDto(31,"Intel","Core Ultra 7","155H"));
        assertEquals(new ProcesadorDto(31,"Intel","Core Ultra 7","155H"),service.crearProcesador(new ProcesadorRequest(" Intel "," Core Ultra 7 ","155H")));
        verify(repository).crearProcesador("Intel","Core Ultra 7","155H");
    }

    @Test void procesadorDuplicadoIgnoraMayusculasYSeRechaza(){
        when(repository.existeFamiliaProcesadorIgnoreCase("core ultra 7")).thenReturn(true);
        assertEquals(HttpStatus.CONFLICT,assertThrows(ResponseStatusException.class,()->service.crearProcesador(new ProcesadorRequest("Intel","core ultra 7",null))).getStatusCode());
        verify(repository,never()).crearProcesador(anyString(),anyString(),any());
    }

    @Test void altaReutilizaElValorExistenteAlCompararMarcaYModeloSinDistinguirMayusculas(){
        when(repository.tipo(3)).thenReturn(new TipoEquipoDto(3,"Mouse",false,"Accesorio"));
        when(repository.valorCanonico("marca","dell")).thenReturn("Dell");when(repository.valorCanonico("modelo","m185")).thenReturn("M185");
        when(repository.interfacesCatalogo()).thenReturn(List.of("Ethernet"));when(repository.crear(any())).thenReturn(15);
        when(repository.obtener(15)).thenReturn(row(15,"Mouse","Disponible",null,"Dell","M185",null));when(repository.interfaces(15)).thenReturn(List.of());
        var request=request(3,"Accesorio","dell","m185",null,"ET-15",List.of());
        try(MockedStatic<ActorActual> actor=mockStatic(ActorActual.class)){
            actor.when(ActorActual::idFuncionario).thenReturn(7);service.crear(request);
            var captor=org.mockito.ArgumentCaptor.forClass(ActivoRequest.class);verify(repository).crear(captor.capture());
            assertEquals("Dell",captor.getValue().marca());assertEquals("M185",captor.getValue().modelo());
        }
    }

    @Test void correccionControladaDeClasificacionAsignadaConservaLaCustodiaYRegistraUnEvento(){
        var before=new ActivoRow(14,"ET-14",3,"Mouse",false,"Principal","Logitech","M185","SN-14","Asignado",LocalDate.of(2025,1,1),null,null,null,null,null,null,null,null,null,null,null);
        var after=new ActivoRow(14,"ET-14",4,"Mouse",false,"Accesorio","Logitech","M185","SN-14","Asignado",LocalDate.of(2025,1,1),null,null,null,null,null,null,null,null,null,null,null);
        when(repository.bloquear(14)).thenReturn(before);when(repository.asignacionesVigentes(14)).thenReturn(1);when(repository.funcionarioAsignadoVigente(14)).thenReturn(22);
        when(repository.tipo(4)).thenReturn(new TipoEquipoDto(4,"Mouse",false,"Accesorio"));when(repository.interfaces(14)).thenReturn(List.of());when(repository.obtener(14)).thenReturn(after);
        try(MockedStatic<ActorActual> actor=mockStatic(ActorActual.class)){
            actor.when(ActorActual::idFuncionario).thenReturn(7);
            service.corregirClasificacion(14,new ClasificacionRequest(4,"Accesorio","Registro ingresado en categoría incorrecta",null,null));
            verify(repository).actualizarClasificacion(14,4,"Accesorio");
            verify(repository).registrarHistorial(eq(14),eq(7),isNull(),eq(22),contains("categoriaEquipo"));
            verify(repository,never()).actualizar(anyInt(),any());
        }
    }

    @Test void clasificacionAsignadaSeRechazaSiEstadoUbicacionYAsignacionNoCoinciden(){
        when(repository.bloquear(14)).thenReturn(new ActivoRow(14,"ET-14",3,"Mouse",false,"Accesorio","Logitech","M185",null,"Disponible",LocalDate.now(),null,null,null,null,null,null,null,null,null,null,null));
        assertEquals(HttpStatus.CONFLICT,assertThrows(ResponseStatusException.class,()->service.corregirClasificacion(14,
                new ClasificacionRequest(4,"Principal","Comentario obligatorio",null,null))).getStatusCode());
        verify(repository,never()).actualizarClasificacion(anyInt(),anyInt(),anyString());
    }

    private static ActivoRequest request(int type,String category,String brand,String model,String serial,String visual,List<InterfazRequest> interfaces){return new ActivoRequest(type,category,brand,model,serial,visual,LocalDate.of(2026,1,1),null,interfaces,"nota",null);}
    private static ActivoRow row(int id,String type,String state,Integer warehouse,String brand,String model,String serial){return row(id,type,state,warehouse,brand,model,serial,"Accesorio");}
    private static ActivoRow row(int id,String type,String state,Integer warehouse,String brand,String model,String serial,String category){return new ActivoRow(id,"ET-14",3,type,false,category,brand,model,serial,state,LocalDate.of(2025,1,1),warehouse,null,null,null,null,null,null,null,null,null,null);}
}
