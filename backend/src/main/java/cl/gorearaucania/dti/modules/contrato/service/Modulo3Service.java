package cl.gorearaucania.dti.modules.contrato.service;

import cl.gorearaucania.dti.modules.contrato.dto.Modulo3Dtos.*;
import cl.gorearaucania.dti.modules.contrato.repository.Modulo3Repository;
import cl.gorearaucania.dti.security.ActorActual;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class Modulo3Service {
    private static final int MAX_PAGE_SIZE=100;
    private static final ZoneId ZONA=ZoneId.of("America/Santiago");
    private static final Set<String> TIPOS_GARANTIA=Set.of("Boleta_Bancaria","Poliza_Seguro","Otros");
    private static final Set<String> TIPOS_GARANTIA_LEGACY=Set.of("Seriedad_Oferta","Fiel_Cumplimiento","Correcta_Ejecucion","Anticipo");
    private static final Set<String> ESTADOS_GARANTIA=Set.of("Vigente","Vencida","Devuelta","Liberada");
    private final Modulo3Repository repository;
    private final Modulo3AlertService alerts;
    private final ExpedienteFolderLockService folderLocks;
    public Modulo3Service(Modulo3Repository repository,Modulo3AlertService alerts){this(repository,alerts,null);}
    @Autowired public Modulo3Service(Modulo3Repository repository,Modulo3AlertService alerts,ExpedienteFolderLockService folderLocks){this.repository=repository;this.alerts=alerts;this.folderLocks=folderLocks;}

    @Transactional(readOnly=true) public List<CatalogoEstado> estadosLicitacion(){return repository.estadosLicitacion();}
    @Transactional(readOnly=true) public List<CatalogoTipoContrato> tiposContrato(){return repository.tiposContrato();}
    @Transactional(readOnly=true) public List<String> estadosContrato(){return repository.estadosContrato();}
    @Transactional(readOnly=true) public List<String> tiposGarantia(){return repository.tiposGarantia();}

    @Transactional
    public ProveedorM3Dto crearProveedor(ProveedorRequest request) {
        if(request==null)throw solicitudInvalida("Faltan los datos del proveedor.");
        String rut=request.rut().toUpperCase(java.util.Locale.ROOT).replaceAll("[.\\s-]", "").trim();
        if(!rutValido(rut))throw solicitudInvalida("Ingresa un RUT válido.");
        validarTextoObligatorio(request.razonSocial(),150,"La razón social");
        validarTexto(request.correoContacto(),100,"correo del proveedor");
        String correo=nuloSiVacio(request.correoContacto());
        if(repository.existeRutProveedorNormalizado(rut))throw new ResponseStatusException(HttpStatus.CONFLICT,"Ya existe un proveedor con ese RUT.");
        return guardarProveedor(()->repository.crearProveedor(rut,request.razonSocial().trim(),correo));
    }

    @Transactional(readOnly=true)
    public Pagina<Licitacion> listarLicitaciones(String q,Integer estado,Boolean conContrato,int pagina,int tamano){
        return listarLicitaciones(q,estado,conContrato,true,pagina,tamano);
    }
    @Transactional(readOnly=true)
    public Pagina<Licitacion> listarLicitaciones(String q,Integer estado,Boolean conContrato,Boolean habilitada,int pagina,int tamano){
        validarPagina(pagina,tamano);validarTexto(q,150,"q");if(estado!=null&&!repository.existeEstado(estado))throw noEncontrado("Estado de licitación no encontrado.");
        long total=repository.contarLicitaciones(nuloSiVacio(q),estado,conContrato,habilitada);
        return page(repository.listarLicitaciones(nuloSiVacio(q),estado,conContrato,habilitada,tamano,pagina*tamano),pagina,tamano,total);
    }
    @Transactional public Licitacion habilitarLicitacion(int id,boolean habilitada){validarId(id);Licitacion actual=repository.obtenerLicitacion(id);if(actual==null)throw noEncontrado("Licitación no encontrada.");if(habilitada&&actual.fechaCierre()==null)throw solicitudInvalida("Para activar una licitación, primero registra su fecha de cierre.");if(repository.habilitarLicitacion(id,habilitada)==0)throw noEncontrado("Licitación no encontrada.");alerts.sincronizar();return exigirLicitacion(id);}
    @Transactional(readOnly=true) public Licitacion obtenerLicitacion(int id){validarId(id);Licitacion x=repository.obtenerLicitacion(id);if(x==null)throw noEncontrado("Licitación no encontrada.");return x;}
    @Transactional
    public Licitacion crearLicitacion(LicitacionRequest x){validarLicitacion(x);if(repository.existeNumeroLicitacion(x.numeroLicitacionId().trim()))throw new ResponseStatusException(HttpStatus.CONFLICT,"Ya existe una licitación con ese ID de Mercado Público.");int actor=ActorActual.idFuncionario();int id=guardar(()->repository.crearLicitacion(limpiar(x),actor));alerts.sincronizar();return exigirLicitacion(id);}
    @Transactional
    public Licitacion crearLicitacionExpediente(LicitacionRequest x,long expedienteId){validarLicitacion(x);int actor=ActorActual.idFuncionario();int id=guardar(()->repository.crearLicitacion(limpiar(x),actor));repository.asociarLicitacionExpediente(id,expedienteId);alerts.sincronizar();return exigirLicitacion(id);}
    @Transactional
    public Licitacion editarLicitacion(int id,LicitacionRequest x){validarId(id);if(repository.obtenerLicitacion(id)==null)throw noEncontrado("Licitación no encontrada.");validarLicitacion(x);guardar(()->repository.editarLicitacion(id,limpiar(x)));alerts.sincronizar();return exigirLicitacion(id);}
    @Transactional
    public Licitacion editarLicitacion(int id,LicitacionRequest x,int actor,String token,long generation){
        if(folderLocks!=null)folderLocks.requireLicitacionMutation(id,actor,token,generation);
        return editarLicitacion(id,x);
    }

    @Transactional(readOnly=true)
    public Pagina<Contrato> listarContratos(String q,Integer proveedor,Integer tipo,String estado,Integer licitacion,int pagina,int tamano){
        return listarContratos(q,proveedor,tipo,estado,licitacion,true,pagina,tamano);
    }
    @Transactional(readOnly=true)
    public Pagina<Contrato> listarContratos(String q,Integer proveedor,Integer tipo,String estado,Integer licitacion,Boolean habilitada,int pagina,int tamano){
        validarPagina(pagina,tamano);validarTexto(q,150,"q");if(proveedor!=null&&!repository.existeProveedor(proveedor))throw noEncontrado("Proveedor no encontrado.");
        if(tipo!=null&&!repository.existeTipo(tipo))throw noEncontrado("Tipo de contrato no encontrado.");
        if(licitacion!=null&&!repository.existeLicitacion(licitacion))throw noEncontrado("Licitación no encontrada.");
        if(estado!=null&&!repository.estadosContrato().contains(estado))throw solicitudInvalida("Estado de contrato inválido.");
        long total=repository.contarContratos(nuloSiVacio(q),proveedor,tipo,estado,licitacion,habilitada);
        return page(repository.listarContratos(nuloSiVacio(q),proveedor,tipo,estado,licitacion,habilitada,tamano,pagina*tamano),pagina,tamano,total);
    }
    @Transactional public Contrato habilitarContrato(int id,boolean habilitada){validarId(id);if(repository.habilitarContrato(id,habilitada)==0)throw noEncontrado("Contrato no encontrado.");alerts.sincronizar();return exigirContrato(id);}
    @Transactional(readOnly=true) public Contrato obtenerContrato(int id){validarId(id);Contrato x=repository.obtenerContrato(id);if(x==null)throw noEncontrado("Contrato no encontrado.");return x;}
    @Transactional
    public Contrato crearContrato(ContratoRequest x){validarContrato(x,null);int actor=ActorActual.idFuncionario();int id=guardar(()->repository.crearContrato(limpiar(x),actor));alerts.sincronizar();return exigirContrato(id);}
    @Transactional
    public Contrato crearContrato(ContratoRequest x,int actor,String token,long generation){
        if(folderLocks!=null){
            String tender=folderLocks.folderForLicitacion(x==null?null:x.idLicitacion()),origin=folderLocks.folderForContrato(x==null?null:x.idContratoOrigen());
            if(tender!=null&&origin!=null&&!tender.equals(origin))throw new org.springframework.web.server.ResponseStatusException(HttpStatus.CONFLICT,"No se pueden relacionar registros de carpetas distintas.");
            String folder=tender!=null?tender:origin;if(folder!=null)folderLocks.requireLease(folder,actor,token,generation);
        }
        return crearContrato(x);
    }
    @Transactional
    public Contrato crearContratoExpediente(ContratoRequest x,long expedienteId){validarContrato(x,null);int actor=ActorActual.idFuncionario();int id=guardar(()->repository.crearContrato(limpiar(x),actor));repository.asociarContratoExpediente(id,expedienteId);alerts.sincronizar();return exigirContrato(id);}
    @Transactional
    public Contrato asociarContratoExpediente(int id,long expedienteId){validarId(id);if(!repository.existeContrato(id))throw noEncontrado("Contrato no encontrado.");if(repository.asociarContratoExpediente(id,expedienteId)!=1)throw noEncontrado("No se pudo vincular el contrato con el expediente.");return exigirContrato(id);}
    @Transactional
    public Contrato editarContrato(int id,ContratoRequest x){validarId(id);if(!repository.existeContrato(id))throw noEncontrado("Contrato no encontrado.");validarContrato(x,id);guardar(()->repository.editarContrato(id,limpiar(x)));alerts.sincronizar();return exigirContrato(id);}
    @Transactional
    public Contrato editarContrato(int id,ContratoRequest x,int actor,String token,long generation){
        if(folderLocks!=null){
            folderLocks.requireContratoMutation(id,actor,token,generation);
            String current=folderLocks.folderForContrato(id),tender=folderLocks.folderForLicitacion(x==null?null:x.idLicitacion()),origin=folderLocks.folderForContrato(x==null?null:x.idContratoOrigen());
            if(current!=null&&((tender!=null&&!current.equals(tender))||(origin!=null&&!current.equals(origin))))throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT,"No se pueden relacionar registros de carpetas distintas desde esta edición.");
        }
        return editarContrato(id,x);
    }

    @Transactional public List<Garantia> listarGarantias(int contrato){return listarGarantias(contrato,true);}
    @Transactional public List<Garantia> listarGarantias(int contrato,boolean habilitada){exigirContrato(contrato);alerts.sincronizar();return repository.listarGarantias(contrato,habilitada);}
    @Transactional public Garantia habilitarGarantia(int contrato,int id,boolean habilitada){exigirContrato(contrato);Garantia g=exigirGarantia(id);if(g.idContrato()!=contrato)throw noEncontrado("La garantía no pertenece al contrato indicado.");if(repository.habilitarGarantia(id,habilitada)==0)throw noEncontrado("Garantía no encontrada.");alerts.sincronizar();return exigirGarantia(id);}
    @Transactional
    public Garantia crearGarantia(int contrato,GarantiaRequest x){exigirContrato(contrato);validarGarantia(x,false);int id=guardar(()->repository.crearGarantia(contrato,normalizar(x)));alerts.sincronizar();return exigirGarantia(id);}
    @Transactional
    public Garantia editarGarantia(int contrato,int id,GarantiaRequest x){exigirContrato(contrato);Garantia before=exigirGarantia(id);if(before.idContrato()!=contrato)throw noEncontrado("La garantía no pertenece al contrato indicado.");validarGarantia(x,x!=null&&TIPOS_GARANTIA_LEGACY.contains(before.tipoGarantia())&&before.tipoGarantia().equals(x.tipoGarantia()),"Cobrada".equals(before.estadoGarantia()));guardar(()->repository.editarGarantia(id,normalizar(x)));alerts.sincronizar();return exigirGarantia(id);}

    private void validarLicitacion(LicitacionRequest x){
        if(x==null)throw solicitudInvalida("Faltan los datos de la licitación.");
        validarTextoObligatorio(x.numeroLicitacionId(),100,"ID Mercado Público");validarTextoObligatorio(x.nombreLicitacion(),255,"Nombre de licitación");
        if(x.idEstadoLicitacion()==null||!repository.existeEstado(x.idEstadoLicitacion()))throw solicitudInvalida("Selecciona un estado de licitación válido.");
        validarUrl(x.urlExpedienteDigital());validarMonto(x.presupuestoEstimado(),"presupuesto estimado");validarMonto(x.montoAdjudicado(),"monto adjudicado");
        if(x.numeroResolucionAdjudicacion()!=null&&x.numeroResolucionAdjudicacion().trim().length()>100)throw solicitudInvalida("El número de resolución no puede superar 100 caracteres.");
        if(x.fechaCierre()==null)throw solicitudInvalida("La fecha de cierre es obligatoria para mantener la licitación habilitada.");
        if(x.fechaPublicacion()!=null&&x.fechaCierre().isBefore(x.fechaPublicacion()))throw solicitudInvalida("La fecha de cierre no puede preceder a la publicación.");
        if(x.fechaPublicacion()!=null&&x.fechaAdjudicacion()!=null&&x.fechaAdjudicacion().isBefore(x.fechaPublicacion()))throw solicitudInvalida("La adjudicación no puede preceder a la publicación.");
        if(x.fechaAdjudicacion()!=null&&x.fechaResolucionAdjudicacion()!=null&&x.fechaResolucionAdjudicacion().isBefore(x.fechaAdjudicacion()))throw solicitudInvalida("La resolución no puede preceder a la adjudicación.");
    }
    private void validarContrato(ContratoRequest x,Integer idActual){
        if(x==null)throw solicitudInvalida("Faltan los datos del contrato.");
        validarTextoObligatorio(x.numeroContrato(),100,"Número de contrato");validarTextoObligatorio(x.nombreContrato(),255,"Nombre de contrato");
        if(x.idTipoContrato()==null||!repository.existeTipo(x.idTipoContrato()))throw solicitudInvalida("Selecciona un tipo de contrato válido.");
        if(x.idProveedor()==null||!repository.existeProveedor(x.idProveedor()))throw solicitudInvalida("Selecciona un proveedor existente.");
        if(x.fechaInicio()==null||x.fechaTermino()==null||!x.fechaTermino().isAfter(x.fechaInicio()))throw solicitudInvalida("La fecha de término debe ser posterior a la fecha de inicio.");
        validarMonto(x.montoTotal(),"monto");
        if(x.diasAlertaContrato()!=null&&(x.diasAlertaContrato()<0||x.diasAlertaContrato()>3650))throw solicitudInvalida("Los días de alerta deben estar entre 0 y 3650.");
        if(x.idLicitacion()!=null&&!repository.existeLicitacion(x.idLicitacion()))throw noEncontrado("Licitación asociada no encontrada.");
        if(x.idContratoOrigen()!=null){if(!repository.existeContrato(x.idContratoOrigen()))throw noEncontrado("Contrato de origen no encontrado.");if(x.idContratoOrigen().equals(idActual))throw solicitudInvalida("Un contrato no puede ser su propio origen.");if(idActual!=null&&repository.esDescendiente(idActual,x.idContratoOrigen()))throw solicitudInvalida("La relación produciría un ciclo entre contratos.");if(x.tipoRelacionOrigen()==null||!List.of("RENOVACION","REVALIDACION","OTRA").contains(x.tipoRelacionOrigen()))throw solicitudInvalida("Selecciona el tipo de relación del contrato de origen.");}
        else if(x.tipoRelacionOrigen()!=null)throw solicitudInvalida("El tipo de relación requiere un contrato de origen.");
        if(x.estadoContrato()==null||!repository.estadosContrato().contains(x.estadoContrato()))throw solicitudInvalida("Selecciona un estado de contrato válido.");
    }
    private void validarGarantia(GarantiaRequest x,boolean conservarTipoAntiguo){validarGarantia(x,conservarTipoAntiguo,false);}
    private void validarGarantia(GarantiaRequest x,boolean conservarTipoAntiguo,boolean conservarEstadoCobrado){
        if(x==null)throw solicitudInvalida("Faltan los datos de la garantía.");
        if(!TIPOS_GARANTIA.contains(x.tipoGarantia())&&!(conservarTipoAntiguo&&TIPOS_GARANTIA_LEGACY.contains(x.tipoGarantia())))throw solicitudInvalida("Selecciona un tipo de garantía válido.");
        if("Otros".equals(x.tipoGarantia()))validarTextoObligatorio(x.otroInstrumento(),100,"Tipo de instrumento");
        validarTextoObligatorio(x.codigoDocumento(),100,"Código o número de documento");
        validarTextoObligatorio(x.entidadEmisora(),100,"Entidad emisora");validarMonto(x.montoGarantizado(),"monto de garantía");
        if(x.fechaVencimiento()==null)throw solicitudInvalida("La fecha de vencimiento es obligatoria.");
        if(x.diasAlertaGarantia()!=null&&(x.diasAlertaGarantia()<0||x.diasAlertaGarantia()>3650))throw solicitudInvalida("Los días de alerta deben estar entre 0 y 3650.");
        if(x.estadoGarantia()!=null&&!ESTADOS_GARANTIA.contains(x.estadoGarantia())&&!(conservarEstadoCobrado&&"Cobrada".equals(x.estadoGarantia())))throw solicitudInvalida("Estado de garantía inválido.");
    }
    private GarantiaRequest normalizar(GarantiaRequest x){
        String status=x.estadoGarantia();LocalDate today=LocalDate.now(ZONA);
        if("Devuelta".equals(status)||"Liberada".equals(status)||"Cobrada".equals(status)){}else status=x.fechaVencimiento().isBefore(today)?"Vencida":"Vigente";
        return new GarantiaRequest(x.tipoGarantia(),"Otros".equals(x.tipoGarantia())?x.otroInstrumento().trim():null,x.codigoDocumento().trim(),x.entidadEmisora().trim(),x.montoGarantizado(),x.fechaVencimiento(),x.diasAlertaGarantia()==null?30:x.diasAlertaGarantia(),status);
    }
    private static LicitacionRequest limpiar(LicitacionRequest x){return new LicitacionRequest(x.numeroLicitacionId().trim(),x.nombreLicitacion().trim(),x.idEstadoLicitacion(),vacioNull(x.urlExpedienteDigital()),x.fechaPublicacion(),x.fechaCierre(),x.fechaAdjudicacion(),x.fechaResolucionAdjudicacion(),vacioNull(x.numeroResolucionAdjudicacion()),x.presupuestoEstimado(),x.montoAdjudicado());}
    private static ContratoRequest limpiar(ContratoRequest x){return new ContratoRequest(x.numeroContrato().trim(),x.nombreContrato().trim(),x.idTipoContrato(),x.idProveedor(),x.montoTotal(),x.fechaInicio(),x.fechaTermino(),x.idLicitacion(),x.idContratoOrigen(),Boolean.TRUE.equals(x.permiteRenovacion()),x.diasAlertaContrato()==null?60:x.diasAlertaContrato(),x.estadoContrato()==null?"En Ejecucion":x.estadoContrato(),x.idContratoOrigen()==null?null:x.tipoRelacionOrigen());}
    private static void validarUrl(String url){if(url==null||url.isBlank())return;if(url.length()>500)throw solicitudInvalida("La URL del expediente no puede superar 500 caracteres.");try{var u=java.net.URI.create(url.trim());if(!List.of("http","https").contains(u.getScheme())||u.getHost()==null)throw new IllegalArgumentException();}catch(Exception e){throw solicitudInvalida("Ingresa una URL de expediente válida (http o https).");}}
    private static void validarMonto(BigDecimal value,String name){if(value!=null&&(value.signum()<0||value.precision()>15||value.scale()>2))throw solicitudInvalida("El "+name+" debe ser no negativo y tener hasta 13 dígitos enteros y 2 decimales.");}
    private static boolean rutValido(String rut){if(rut==null||!rut.matches("[0-9]{7,8}[0-9K]"))return false;int sum=0,mul=2;for(int i=rut.length()-2;i>=0;i--){sum+=(rut.charAt(i)-'0')*mul;mul=mul==7?2:mul+1;}int mod=11-sum%11;char dv=mod==11?'0':mod==10?'K':(char)('0'+mod);return rut.charAt(rut.length()-1)==dv;}
    private static void validarTextoObligatorio(String value,int max,String name){if(value==null||value.isBlank()||value.trim().length()>max)throw solicitudInvalida(name+" es obligatorio y admite hasta "+max+" caracteres.");}
    private static void validarTexto(String value,int max,String name){if(value!=null&&value.length()>max)throw solicitudInvalida(name+" no puede superar "+max+" caracteres.");}
    private static void validarId(Integer id){if(id==null||id<1)throw solicitudInvalida("Identificador inválido.");}
    private static void validarPagina(int page,int size){if(page<0||size<1||size>MAX_PAGE_SIZE||page>Integer.MAX_VALUE/size)throw solicitudInvalida("Paginación inválida; el tamaño máximo es "+MAX_PAGE_SIZE+".");}
    private Contrato exigirContrato(int id){Contrato x=repository.obtenerContrato(id);if(x==null)throw noEncontrado("Contrato no encontrado.");return x;}
    private Licitacion exigirLicitacion(int id){Licitacion x=repository.obtenerLicitacion(id);if(x==null)throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,"No se pudo recuperar la licitación guardada.");return x;}
    private Garantia exigirGarantia(int id){Garantia x=repository.obtenerGarantia(id);if(x==null)throw noEncontrado("Garantía no encontrada.");return x;}
    private static String nuloSiVacio(String x){return x==null||x.isBlank()?null:x.trim();}
    private static String vacioNull(String x){return x==null||x.isBlank()?null:x.trim();}
    private static ResponseStatusException solicitudInvalida(String m){return new ResponseStatusException(HttpStatus.BAD_REQUEST,m);}
    private static ResponseStatusException noEncontrado(String m){return new ResponseStatusException(HttpStatus.NOT_FOUND,m);}
    private static <T> int guardar(java.util.function.IntSupplier operation){try{return operation.getAsInt();}catch(DataIntegrityViolationException e){throw new ResponseStatusException(HttpStatus.CONFLICT,"El registro contradice una relación o restricción existente.");}}
    private static ProveedorM3Dto guardarProveedor(java.util.function.Supplier<ProveedorM3Dto> operation){try{return operation.get();}catch(DataIntegrityViolationException e){throw new ResponseStatusException(HttpStatus.CONFLICT,"Ya existe un proveedor con ese RUT.");}}
    private static <T> Pagina<T> page(List<T> rows,int number,int size,long total){return new Pagina<>(rows,number,size,total,(int)Math.ceil((double)total/size));}
}
