package cl.gorearaucania.dti.modules.licencia.service;

import cl.gorearaucania.dti.modules.licencia.dto.LicenciaDtos.*;
import cl.gorearaucania.dti.modules.licencia.repository.LicenciaRepository;
import cl.gorearaucania.dti.modules.licencia.repository.LicenciaRepository.LicenciaLock;
import cl.gorearaucania.dti.security.ActorActual;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class LicenciaService {
    private static final int MAX_PAGE_SIZE=100;
    private static final int DIAS_ALERTA_INICIAL=30;
    private static final ZoneId ZONA_INSTITUCIONAL=ZoneId.of("America/Santiago");
    private final LicenciaRepository repository;
    private final Clock clock;
    @Autowired
    public LicenciaService(LicenciaRepository repository) {
        this(repository,Clock.system(ZONA_INSTITUCIONAL));
    }
    LicenciaService(LicenciaRepository repository,Clock clock) { this.repository=repository;this.clock=clock; }

    @Transactional(readOnly=true)
    public PaginaDto<LicenciaDto> listar(String q,String software,Integer proveedorId,String tipo,String estado,int page,int size) {
        return listar(q,software,proveedorId,tipo,estado,page,size,true);
    }

    @Transactional(readOnly=true)
    public PaginaDto<LicenciaDto> inactivas(String q,String software,Integer proveedorId,String tipo,String estado,int page,int size) {
        return listar(q,software,proveedorId,tipo,estado,page,size,false);
    }

    private PaginaDto<LicenciaDto> listar(String q,String software,Integer proveedorId,String tipo,String estado,int page,int size,boolean activa) {
        validarPagina(page,size);
        if(q!=null&&q.length()>150||software!=null&&software.length()>150||tipo!=null&&tipo.length()>50)
            throw bad("Los filtros exceden la longitud permitida.");
        if(proveedorId!=null&&proveedorId<1)throw bad("idProveedor inválido.");
        if(estado!=null&&!estado.isBlank()&&!List.of("Vigente","Por Vencer","Alerta <14","Vencida").contains(estado))throw bad("Estado de vigencia inválido.");
        LocalDate hoy=hoy();
        long total=repository.contar(q,software,proveedorId,tipo,estado,hoy,activa);
        List<LicenciaDto> rows=repository.listar(q,software,proveedorId,tipo,estado,hoy,activa,size,(long)page*size);
        return pagina(rows,page,size,total);
    }

    @Transactional(readOnly=true)
    public LicenciaDto obtener(Integer id) {
        validarId(id);LicenciaDto dto=repository.obtener(id,hoy());
        if(dto==null)throw notFound("Licencia no encontrada.");return dto;
    }

    @Transactional(readOnly=true)
    public List<ProveedorDto> proveedores(String q) {
        if(q!=null&&q.length()>120)throw bad("q no puede superar 120 caracteres.");
        return repository.buscarProveedores(q,50);
    }

    @Transactional
    public LicenciaDto crear(CrearLicenciaRequest request) {
        validarFechas(request.fechaInicio(),request.fechaVencimiento());
        int dias=request.diasAlertaPrevia()==null?DIAS_ALERTA_INICIAL:validarDias(request.diasAlertaPrevia());
        int proveedorId=resolverProveedor(request.idProveedor(),request.proveedorNuevo());
        LocalDate hoy=hoy();String estado=estado(request.fechaVencimiento(),dias,hoy);
        Integer id=repository.crear(limpiar(request.nombreSoftware()),limpiar(request.tipoLicencia()),proveedorId,
                request.cantidadTotal(),request.fechaInicio(),request.fechaVencimiento(),dias,estado);
        int actor=ActorActual.idFuncionario();
        repository.historial(id,actor,"Creacion","Licencia registrada. Estado inicial: "+estado+"; días de alerta previa: "+dias+".");
        if("Por Vencer".equals(estado))repository.historial(id,actor,"Alerta_Generada",
                "La licencia fue registrada dentro del umbral de alerta. Vencimiento: "+request.fechaVencimiento()+".");
        return exigir(id);
    }

    @Transactional
    public LicenciaDto editar(Integer id,EditarLicenciaRequest request) {
        validarId(id);validarFechas(request.fechaInicio(),request.fechaVencimiento());validarDias(request.diasAlertaPrevia());
        LicenciaLock before=repository.bloquear(id);if(before==null)throw notFound("Licencia no encontrada.");
        if(!before.activa())throw bad("No se puede modificar una licencia inactiva.");
        if(!repository.existeProveedor(request.idProveedor()))throw notFound("Proveedor no encontrado.");
        boolean changed=!Objects.equals(before.nombre(),limpiar(request.nombreSoftware()))
                ||!Objects.equals(before.tipo(),limpiar(request.tipoLicencia()))
                ||!Objects.equals(before.proveedorId(),request.idProveedor())
                ||!Objects.equals(before.cantidad(),request.cantidadTotal())
                ||!Objects.equals(before.inicio(),request.fechaInicio())
                ||!Objects.equals(before.vencimiento(),request.fechaVencimiento())
                ||!Objects.equals(before.dias(),request.diasAlertaPrevia());
        String newState=estado(request.fechaVencimiento(),request.diasAlertaPrevia(),hoy());
        if(!changed) {
            if(!newState.equals(before.estadoAlmacenado()))repository.actualizarEstado(id,newState);
            return exigir(id);
        }
        repository.actualizar(id,limpiar(request.nombreSoftware()),limpiar(request.tipoLicencia()),request.idProveedor(),
                request.cantidadTotal(),request.fechaInicio(),request.fechaVencimiento(),request.diasAlertaPrevia(),newState);
        String detail=detalleCambios(before,request.nombreSoftware(),request.tipoLicencia(),request.idProveedor(),
                request.cantidadTotal(),request.fechaInicio(),request.fechaVencimiento(),request.diasAlertaPrevia(),request.observacion());
        int actor=ActorActual.idFuncionario();repository.historial(id,actor,"Modificacion_Parametros",detail);
        registrarTransicion(id,actor,estado(before.vencimiento(),before.dias(),hoy()),newState,request.fechaVencimiento());
        return exigir(id);
    }

    @Transactional
    public LicenciaDto renovar(Integer id,RenovarLicenciaRequest request) {
        validarId(id);validarFechas(request.fechaInicio(),request.fechaVencimiento());
        LicenciaLock before=repository.bloquear(id);if(before==null)throw notFound("Licencia no encontrada.");
        if(!before.activa())throw bad("No se puede renovar una licencia inactiva.");
        int cantidad=request.cantidadTotal()==null?before.cantidad():request.cantidadTotal();
        int dias=request.diasAlertaPrevia()==null?before.dias():validarDias(request.diasAlertaPrevia());
        String newState=estado(request.fechaVencimiento(),dias,hoy());
        boolean changed=!Objects.equals(before.inicio(),request.fechaInicio())||!Objects.equals(before.vencimiento(),request.fechaVencimiento())
                ||!Objects.equals(before.cantidad(),cantidad)||!Objects.equals(before.dias(),dias);
        if(!changed)throw bad("La renovación debe incluir al menos un cambio real.");
        repository.actualizar(id,before.nombre(),before.tipo(),before.proveedorId(),cantidad,request.fechaInicio(),
                request.fechaVencimiento(),dias,newState);
        int actor=ActorActual.idFuncionario();
        repository.historial(id,actor,"Renovacion","Renovación de licencia. Vencimiento anterior: "+before.vencimiento()
                +"; nuevo: "+request.fechaVencimiento()+". Cantidad anterior: "+before.cantidad()+"; nueva: "+cantidad
                +". Días de alerta anteriores: "+before.dias()+"; nuevos: "+dias+observacion(request.observacion()));
        registrarTransicion(id,actor,estado(before.vencimiento(),before.dias(),hoy()),newState,request.fechaVencimiento());
        return exigir(id);
    }

    @Transactional
    public LicenciaDto reactivar(Integer id,RenovarLicenciaRequest request) {
        validarId(id);validarFechas(request.fechaInicio(),request.fechaVencimiento());
        if(request.observacion()!=null&&request.observacion().length()>2000)throw bad("La observación no puede superar 2000 caracteres.");
        LicenciaLock before=repository.bloquear(id);if(before==null)throw notFound("Licencia no encontrada.");
        if(before.activa())throw bad("La licencia ya está activa.");
        int cantidad=request.cantidadTotal()==null?before.cantidad():request.cantidadTotal();
        int dias=request.diasAlertaPrevia()==null?before.dias():validarDias(request.diasAlertaPrevia());
        String newState=estado(request.fechaVencimiento(),dias,hoy());
        if(repository.reactivar(id,cantidad,request.fechaInicio(),request.fechaVencimiento(),dias,newState)!=1)
            throw conflict("La licencia cambió de estado. Actualiza la página e inténtalo nuevamente.");
        repository.historial(id,ActorActual.idFuncionario(),"Reactivacion","Licencia reactivada como una nueva adquisición. Inicio anterior: "+before.inicio()+"; nuevo: "+request.fechaInicio()
                +". Vencimiento anterior: "+before.vencimiento()+"; nuevo: "+request.fechaVencimiento()+". Cantidad anterior: "+before.cantidad()+"; nueva: "+cantidad
                +". Días de alerta anteriores: "+before.dias()+"; nuevos: "+dias+observacion(request.observacion()));
        return exigir(id);
    }

    @Transactional
    public LicenciaDto inactivar(Integer id,String observacion) {
        validarId(id);
        if(observacion==null||observacion.isBlank())throw bad("La observación es obligatoria para inactivar una licencia.");
        if(observacion.length()>2000)throw bad("La observación no puede superar 2000 caracteres.");
        LicenciaLock licencia=repository.bloquear(id);
        if(licencia==null)throw notFound("Licencia no encontrada.");
        if(!licencia.activa())throw bad("La licencia ya está inactiva.");
        repository.inactivar(id);
        repository.historial(id,ActorActual.idFuncionario(),"Inactivacion","Licencia marcada como inactiva.\nObservación: "+observacion.trim());
        return exigir(id);
    }

    @Transactional
    public CambioMasivoResultadoDto cambiarDiasMasivos(int dias) {
        validarDias(dias);LocalDate hoy=hoy();int actor=ActorActual.idFuncionario();long updated=0;
        for(LicenciaLock before:repository.bloquearTodas()) {
            if(before.dias()==dias)continue;
            String oldCalculated=estado(before.vencimiento(),before.dias(),hoy);
            String newCalculated=estado(before.vencimiento(),dias,hoy);
            repository.actualizarDiasEstado(before.id(),dias,newCalculated);
            repository.historial(before.id(),actor,"Modificacion_Parametros",
                    "Cambio masivo de días de alerta previa: "+before.dias()+" → "+dias+". Estado calculado: "+oldCalculated+" → "+newCalculated+".");
            registrarTransicion(before.id(),actor,oldCalculated,newCalculated,before.vencimiento());
            updated++;
        }
        return new CambioMasivoResultadoDto(dias,updated);
    }

    @Transactional(readOnly=true)
    public PaginaDto<LicenciaDto> alertas(int page,int size) {
        validarPagina(page,size);LocalDate hoy=hoy();long total=repository.contarAlertas(hoy);
        return pagina(repository.alertas(hoy,size,(long)page*size),page,size,total);
    }

    @Transactional(readOnly=true)
    public PaginaDto<EventoHistorialDto> historial(Integer id,int page,int size) {
        validarId(id);validarPagina(page,size);if(repository.obtener(id,hoy())==null)throw notFound("Licencia no encontrada.");
        long total=repository.contarHistorial(id);return pagina(repository.historial(id,size,(long)page*size),page,size,total);
    }

    public List<Integer> idsParaRevisar(){return repository.ids();}

    @Transactional
    public void sincronizarEstado(Integer id) {
        LicenciaLock row=repository.bloquear(id);if(row==null)return;
        String calculated=estado(row.vencimiento(),row.dias(),hoy());
        if(calculated.equals(row.estadoAlmacenado()))return;
        repository.actualizarEstado(id,calculated);
        registrarTransicion(id,null,row.estadoAlmacenado(),calculated,row.vencimiento());
    }

    private int resolverProveedor(Integer id,ProveedorNuevoRequest nuevo) {
        if((id==null)==(nuevo==null))throw bad("Selecciona un proveedor existente o ingresa los datos de un proveedor nuevo.");
        if(id!=null){if(!repository.existeProveedor(id))throw notFound("Proveedor no encontrado.");return id;}
        String rut=normalizarRut(nuevo.rut());
        if(repository.rutExisteNormalizado(rut))throw conflict("Ya existe un proveedor con ese RUT. Selecciónalo desde el listado.");
        try{return repository.crearProveedor(rut,limpiar(nuevo.razonSocial()),vacioNull(nuevo.correoContacto())).idProveedor();}
        catch(DataIntegrityViolationException ex){throw conflict("Ya existe un proveedor con ese RUT.");}
    }

    private LicenciaDto exigir(Integer id){LicenciaDto result=repository.obtener(id,hoy());if(result==null)throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,"No se pudo recuperar la licencia guardada.");return result;}

    private void registrarTransicion(Integer id,Integer actor,String from,String to,LocalDate vencimiento) {
        if(Objects.equals(from,to))return;
        if("Por Vencer".equals(to))repository.historial(id,actor,"Alerta_Generada",
                "La licencia ingresó al rango de alerta. Estado anterior: "+from+"; estado nuevo: "+to+"; vencimiento: "+vencimiento+".");
        else if("Vencida".equals(to))repository.historial(id,actor,"Vencimiento_Automatico",
                "La licencia cambió de estado. Estado anterior: "+from+"; estado nuevo: "+to+"; vencimiento: "+vencimiento+".");
    }

    private static String detalleCambios(LicenciaLock old,String nombre,String tipo,Integer proveedor,Integer cantidad,
                                         LocalDate inicio,LocalDate vencimiento,Integer dias,String nota) {
        List<String> changes=new ArrayList<>();
        if(!Objects.equals(old.nombre(),limpiar(nombre)))changes.add("Software: "+old.nombre()+" → "+limpiar(nombre));
        if(!Objects.equals(old.tipo(),limpiar(tipo)))changes.add("Tipo: "+old.tipo()+" → "+limpiar(tipo));
        if(!Objects.equals(old.proveedorId(),proveedor))changes.add("Proveedor: "+old.proveedorId()+" → "+proveedor);
        if(!Objects.equals(old.cantidad(),cantidad))changes.add("Cantidad: "+old.cantidad()+" → "+cantidad);
        if(!Objects.equals(old.inicio(),inicio))changes.add("Inicio: "+old.inicio()+" → "+inicio);
        if(!Objects.equals(old.vencimiento(),vencimiento))changes.add("Vencimiento: "+old.vencimiento()+" → "+vencimiento);
        if(!Objects.equals(old.dias(),dias))changes.add("Días de alerta: "+old.dias()+" → "+dias);
        String result="Parámetros modificados:\n- "+String.join("\n- ",changes);
        return result+observacion(nota);
    }
    private static String observacion(String value){return value==null||value.isBlank()?"":"\nObservación: "+value.trim();}
    private static String estado(LocalDate vencimiento,int dias,LocalDate hoy){long remaining=java.time.temporal.ChronoUnit.DAYS.between(hoy,vencimiento);return remaining<0?"Vencida":remaining<=dias?"Por Vencer":"Vigente";}
    private LocalDate hoy(){return LocalDate.now(clock.withZone(ZONA_INSTITUCIONAL));}
    private static int validarDias(Integer dias){if(dias==null||dias<0)throw bad("Los días de alerta deben ser un entero no negativo.");return dias;}
    private static void validarFechas(LocalDate inicio,LocalDate vencimiento){if(inicio==null||vencimiento==null)throw bad("Las fechas de inicio y vencimiento son obligatorias.");if(vencimiento.isBefore(inicio))throw bad("La fecha de vencimiento no puede ser anterior al inicio.");}
    private static void validarId(Integer id){if(id==null||id<1)throw bad("idLicencia debe ser positivo.");}
    private static void validarPagina(int page,int size){if(page<0||size<1||size>MAX_PAGE_SIZE)throw bad("Paginación inválida.");}
    private static String limpiar(String value){return value==null?"":value.trim();}
    private static String vacioNull(String value){return value==null||value.isBlank()?null:value.trim();}
    private static String normalizarRut(String rut){return rut.trim().replaceAll("[.\\s]","").toUpperCase(Locale.ROOT);}
    private static <T> PaginaDto<T> pagina(List<T> rows,int page,int size,long total){return new PaginaDto<>(rows,page,size,total,(int)((total+size-1)/size));}
    private static ResponseStatusException bad(String m){return new ResponseStatusException(HttpStatus.BAD_REQUEST,m);}
    private static ResponseStatusException notFound(String m){return new ResponseStatusException(HttpStatus.NOT_FOUND,m);}
    private static ResponseStatusException conflict(String m){return new ResponseStatusException(HttpStatus.CONFLICT,m);}
}
