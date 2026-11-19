package cl.gorearaucania.dti.modules.licencia.service;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class LicenciaEstadoScheduler {
    private static final Logger log=LoggerFactory.getLogger(LicenciaEstadoScheduler.class);
    private final LicenciaService service;
    public LicenciaEstadoScheduler(LicenciaService service){this.service=service;}

    @Scheduled(cron="0 0 1 * * *",zone="America/Santiago")
    public void sincronizarDiariamente(){
        List<Integer> ids;
        try{ids=service.idsParaRevisar();}
        catch(RuntimeException ex){log.error("No se pudo obtener la lista de licencias para sincronizar vigencia",ex);return;}
        for(Integer id:ids){
            try{service.sincronizarEstado(id);}
            catch(RuntimeException ex){log.error("No se pudo sincronizar vigencia de licencia {}. Se reintentará en la próxima ejecución.",id,ex);}
        }
    }
}
