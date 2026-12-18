package cl.gorearaucania.dti.modules.contrato.service;

import cl.gorearaucania.dti.modules.contrato.dto.Modulo3Dtos.*;
import cl.gorearaucania.dti.modules.contrato.repository.Modulo3AlertRepository;
import cl.gorearaucania.dti.modules.contrato.repository.Modulo3AlertRepository.Evento;
import cl.gorearaucania.dti.modules.contrato.repository.Modulo3Repository;
import cl.gorearaucania.dti.security.ActorActual;
import java.time.LocalDate;
import java.time.ZoneId;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class Modulo3AlertService {
    private static final ZoneId ZONA=ZoneId.of("America/Santiago");
    private static final int MAX_PAGE_SIZE=100;
    private final Modulo3AlertRepository repository;
    private final Modulo3Repository records;
    public Modulo3AlertService(Modulo3AlertRepository repository,Modulo3Repository records){this.repository=repository;this.records=records;}

    @Transactional
    public void sincronizar(){
        LocalDate today=LocalDate.now(ZONA);var config=repository.configuracion();
        // El vencimiento se deriva de la fecha. Estados manuales y garantías cobradas se conservan.
        records.sincronizarEstadosGarantia();
        var eventos=repository.eventos(today,config.diasAnticipacionCierreLicitacion(),config.diasAnticipacionContrato(),config.diasAnticipacionGarantia());
        eventos.forEach(repository::upsert);
        repository.cerrarEventosCaducados(config.diasAnticipacionCierreLicitacion(),config.diasAnticipacionContrato(),config.diasAnticipacionGarantia());
    }
    @Transactional(readOnly=true)
    public Pagina<Alerta> listar(String categoria,String tipo,String estado,int pagina,int tamano){
        validarPagina(pagina,tamano);validarFiltro(categoria,tipo,estado);
        long total=repository.contar(categoria,tipo,estado);
        return new Pagina<>(repository.listar(categoria,tipo,estado,tamano,pagina*tamano),pagina,tamano,total,(int)Math.ceil((double)total/tamano));
    }
    @Transactional(readOnly=true) public ConfiguracionAlertas configuracion(){return repository.configuracion();}
    @Transactional(readOnly=true) public ResumenAlertas resumen(){return repository.resumen();}
    @Transactional public ConfiguracionAlertas actualizarConfiguracion(ConfiguracionAlertasRequest request){
        if(request==null)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Faltan los umbrales de alerta.");
        var current=repository.configuracion();
        int tender=request.diasAnticipacionCierreLicitacion()==null?current.diasAnticipacionCierreLicitacion():request.diasAnticipacionCierreLicitacion();
        int contract=request.diasAnticipacionContrato()==null?current.diasAnticipacionContrato():request.diasAnticipacionContrato();
        int guarantee=request.diasAnticipacionGarantia()==null?current.diasAnticipacionGarantia():request.diasAnticipacionGarantia();
        if(tender<0||tender>365||contract<0||contract>3650||guarantee<0||guarantee>3650)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Los umbrales deben estar entre 0 y 3650 días, y el de licitaciones entre 0 y 365 días.");
        repository.actualizarConfiguracion(tender,contract,guarantee,ActorActual.idFuncionario());
        sincronizar();return repository.configuracion();
    }
    @Transactional public void revisar(long id){validarId(id);if(!repository.revisar(id,ActorActual.idFuncionario()))exigirActiva(id);}
    @Transactional public void resolver(long id,String nota){
        validarId(id);if(nota!=null&&nota.length()>1000)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"La nota no puede superar 1000 caracteres.");
        String clean=nota==null||nota.isBlank()?null:nota.trim();if(!repository.resolver(id,ActorActual.idFuncionario(),clean))exigirActiva(id);
    }
    private void exigirActiva(long id){if(!repository.existe(id))throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Alerta no encontrada.");throw new ResponseStatusException(HttpStatus.CONFLICT,"La alerta ya fue resuelta.");}
    private static void validarPagina(int p,int s){if(p<0||s<1||s>MAX_PAGE_SIZE||p>Integer.MAX_VALUE/s)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Paginación inválida; el tamaño máximo es 100.");}
    private static void validarId(long id){if(id<1)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Identificador de alerta inválido.");}
    private static void validarFiltro(String categoria,String tipo,String estado){
        if(categoria!=null&&!java.util.Set.of("LICITACION","CONTRATO","GARANTIA").contains(categoria))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Categoría de alerta inválida.");
        if(tipo!=null&&!java.util.Set.of("LICITACION_CIERRE","CONTRATO_VENCIMIENTO","CONTRATO_RENOVACION","GARANTIA_VENCIMIENTO").contains(tipo))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Tipo de alerta inválido.");
        if(estado!=null&&!java.util.Set.of("ACTIVA","RESUELTA").contains(estado))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Estado de alerta inválido.");
    }
}
