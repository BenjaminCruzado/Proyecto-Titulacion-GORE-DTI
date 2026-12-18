package cl.gorearaucania.dti.modules.contrato.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import cl.gorearaucania.dti.modules.contrato.dto.Modulo3Dtos.*;
import cl.gorearaucania.dti.modules.contrato.repository.Modulo3Repository;
import cl.gorearaucania.dti.security.ActorActual;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class Modulo3ServiceTest {
    @Mock Modulo3Repository repository;
    @Mock Modulo3AlertService alerts;
    @AfterEach void limpiarSecurityContext(){org.springframework.security.core.context.SecurityContextHolder.clearContext();}

    @Test void permiteCrearLicitacionSinUrlYConMontosSeparados(){
        var request=new LicitacionRequest("1234-5-LQ26","Servicio de prueba",2,null,LocalDate.now(),LocalDate.now().plusDays(10),null,null,null,
                new BigDecimal("1000000"),null);
        var saved=new Licitacion(8,"1234-5-LQ26","Servicio de prueba","Publicada",2,null,LocalDate.now(),LocalDate.now().plusDays(10),null,null,null,
                new BigDecimal("1000000"),null,11,Instant.now(),null,null);
        when(repository.existeEstado(2)).thenReturn(true);when(repository.crearLicitacion(any(),eq(11))).thenReturn(8);when(repository.obtenerLicitacion(8)).thenReturn(saved);
        var service=new Modulo3Service(repository,alerts);
        try(MockedStatic<ActorActual> actor=mockStatic(ActorActual.class)){actor.when(ActorActual::idFuncionario).thenReturn(11);
            assertEquals(saved,service.crearLicitacion(request));}
        verify(repository).crearLicitacion(argThat(x->x.urlExpedienteDigital()==null&&x.presupuestoEstimado().compareTo(new BigDecimal("1000000"))==0&&x.montoAdjudicado()==null),eq(11));
        verify(alerts).sincronizar();
    }

    @Test void informaCuandoElIdMercadoPublicoYaEstaRegistrado(){
        when(repository.existeEstado(2)).thenReturn(true);
        when(repository.existeNumeroLicitacion("1234-5-LQ26")).thenReturn(true);
        var request=new LicitacionRequest("1234-5-LQ26","Servicio de prueba",2,null,null,LocalDate.now().plusDays(10),null,null,null,null,null);
        var service=new Modulo3Service(repository,alerts);

        var error=assertThrows(ResponseStatusException.class,()->service.crearLicitacion(request));

        assertEquals(HttpStatus.CONFLICT,error.getStatusCode());
        assertTrue(error.getReason().contains("Ya existe una licitación"));
        verify(repository,never()).crearLicitacion(any(),anyInt());
    }

    @Test void rechazaMontosNegativosEnContratoAntesDeInsertar(){
        when(repository.existeTipo(1)).thenReturn(true);when(repository.existeProveedor(2)).thenReturn(true);
        var request=new ContratoRequest("C-1","Contrato prueba",1,2,new BigDecimal("-1"),LocalDate.now(),LocalDate.now().plusDays(2),null,null,false,60,"En Ejecucion");
        var service=new Modulo3Service(repository,alerts);
        var error=assertThrows(ResponseStatusException.class,()->service.crearContrato(request));
        assertEquals(HttpStatus.BAD_REQUEST,error.getStatusCode());verify(repository,never()).crearContrato(any(),anyInt());
    }

    @Test void exigeClasificarLaRelacionCuandoSeIndicaContratoDeOrigen(){
        when(repository.existeTipo(1)).thenReturn(true);when(repository.existeProveedor(2)).thenReturn(true);when(repository.existeContrato(3)).thenReturn(true);
        var request=new ContratoRequest("C-2","Contrato derivado",1,2,null,LocalDate.now(),LocalDate.now().plusDays(30),null,3,false,60,"En Ejecucion");
        var service=new Modulo3Service(repository,alerts);
        var error=assertThrows(ResponseStatusException.class,()->service.crearContrato(request));
        assertEquals(HttpStatus.BAD_REQUEST,error.getStatusCode());verify(repository,never()).crearContrato(any(),anyInt());
    }

    @Test void exigeTipoDeInstrumentoCuandoGarantiaEsOtros(){
        when(repository.obtenerContrato(4)).thenReturn(new Contrato(4,"C-4","Contrato",1,"Servicio",1,"11-1","Proveedor",null,
                null,LocalDate.now(),LocalDate.now().plusDays(1),null,null,null,null,null,false,60,"En Ejecucion",1,Instant.now(),List.of()));
        var request=new GarantiaRequest("Otros","","DOC-1","Emisor",null,LocalDate.now().plusDays(30),30,"Vigente");
        var service=new Modulo3Service(repository,alerts);
        var error=assertThrows(ResponseStatusException.class,()->service.crearGarantia(4,request));
        assertEquals(HttpStatus.BAD_REQUEST,error.getStatusCode());verify(repository,never()).crearGarantia(anyInt(),any());
    }
}
