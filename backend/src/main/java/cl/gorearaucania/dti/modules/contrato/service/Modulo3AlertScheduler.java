package cl.gorearaucania.dti.modules.contrato.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class Modulo3AlertScheduler {
    private static final Logger log=LoggerFactory.getLogger(Modulo3AlertScheduler.class);
    private final Modulo3AlertService service;
    public Modulo3AlertScheduler(Modulo3AlertService service){this.service=service;}
    @Scheduled(cron="0 10 0 * * *",zone="America/Santiago")
    public void actualizarAlertas(){try{service.sincronizar();}catch(RuntimeException e){log.error("No se pudieron sincronizar las alertas de contratos y licitaciones; se reintentará en la próxima ejecución.",e);}}
}
