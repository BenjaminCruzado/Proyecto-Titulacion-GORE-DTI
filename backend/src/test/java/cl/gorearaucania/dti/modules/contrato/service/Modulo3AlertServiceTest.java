package cl.gorearaucania.dti.modules.contrato.service;

import static org.mockito.Mockito.*;

import cl.gorearaucania.dti.modules.contrato.repository.Modulo3AlertRepository;
import cl.gorearaucania.dti.modules.contrato.repository.Modulo3AlertRepository.Evento;
import cl.gorearaucania.dti.modules.contrato.repository.Modulo3Repository;
import cl.gorearaucania.dti.modules.contrato.dto.Modulo3Dtos.ConfiguracionAlertas;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class Modulo3AlertServiceTest {
    @Mock Modulo3AlertRepository alerts;
    @Mock Modulo3Repository records;
    @Test void sincronizaEstadosGeneraEventosIdempotentesYCierraLosQueYaNoAplican(){
        when(alerts.configuracion()).thenReturn(new ConfiguracionAlertas(0,60,30,null));
        var event=new Evento("LICITACION_CIERRE","LICITACION","ALTA",17,null,null,LocalDate.now(),"Cierre hoy","Motivo");
        when(alerts.eventos(any(),eq(0),eq(60),eq(30))).thenReturn(List.of(event));
        new Modulo3AlertService(alerts,records).sincronizar();
        verify(records).sincronizarEstadosGarantia();verify(alerts).upsert(event);verify(alerts).cerrarEventosCaducados(0,60,30);
    }
}
