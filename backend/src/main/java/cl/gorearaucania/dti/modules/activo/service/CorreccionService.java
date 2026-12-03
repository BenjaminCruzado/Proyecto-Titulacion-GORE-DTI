package cl.gorearaucania.dti.modules.activo.service;

import cl.gorearaucania.dti.modules.activo.dto.CorreccionDtos.*;
import cl.gorearaucania.dti.modules.activo.repository.CorreccionRepository;
import cl.gorearaucania.dti.modules.activo.repository.CorreccionRepository.*;
import cl.gorearaucania.dti.modules.activo.repository.ActivoRepository;
import cl.gorearaucania.dti.security.ActorActual;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CorreccionService {
    private static final int MAX_SIZE=100;
    private final CorreccionRepository repository;
    private final ActivoRepository activoRepository;
    private final HistorialActivoService historial;
    public CorreccionService(CorreccionRepository repository, ActivoRepository activoRepository,
                             HistorialActivoService historial) {
        this.repository=repository;this.activoRepository=activoRepository;this.historial=historial;
    }

    @Transactional
    public SolicitudDto solicitar(SolicitudRequest request) {
        ReferenciaAsignacion referencia=repository.referenciaAsignacion(request.idAsignacion());
        if(referencia==null) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Asignación no encontrada.");
        // Orden común de bloqueo: funcionario -> activo -> asignación.
        // La deshabilitación usa el mismo primer bloqueo para impedir altas tardías de correcciones.
        String estadoFuncionario=repository.bloquearFuncionario(referencia.idFuncionario());
        if(estadoFuncionario==null) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Funcionario de la asignación no encontrado.");
        if(!"Activo".equals(estadoFuncionario)) throw conflicto("Solo se pueden solicitar correcciones para funcionarios Activos.");
        repository.bloquearActivo(referencia.idActivo());
        SolicitudBase asignacion=repository.bloquearAsignacion(request.idAsignacion());
        if(asignacion==null) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Asignación no encontrada.");
        if(!asignacion.idFuncionario().equals(referencia.idFuncionario())
                || !asignacion.idActivo().equals(referencia.idActivo()))
            throw conflicto("La asignación cambió mientras se iniciaba la solicitud de corrección.");
        validarAsignacion(asignacion, request.idAsignacion());
        if(repository.tienePendiente(request.idAsignacion())) throw conflicto("Ya existe una solicitud pendiente para esta asignación.");
        int actor=ActorActual.idFuncionario();
        Integer id=repository.crearSolicitud(request.idAsignacion(),actor,request.motivo().trim());
        return encontrarSolicitud(id,"Pendiente");
    }

    @Transactional
    public ResolucionDto resolver(Integer id, ResolucionRequest request) {
        if(id==null||id<1) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"idCorreccion inválido.");
        String decision=request.decision().trim().toUpperCase(java.util.Locale.ROOT);
        if(!List.of("APROBAR","RECHAZAR").contains(decision)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"La decisión debe ser APROBAR o RECHAZAR.");
        if("RECHAZAR".equals(decision)&&(request.motivoRechazo()==null||request.motivoRechazo().isBlank()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"El motivo de rechazo es obligatorio.");
        Integer funcionarioId=repository.funcionarioDeCorreccion(id);
        if(funcionarioId==null) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Solicitud de corrección no encontrada.");
        int actor=ActorActual.idFuncionario();
        String estadoFuncionario=repository.bloquearFuncionario(funcionarioId);
        if(estadoFuncionario==null) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Funcionario de la asignación no encontrado.");
        if(!"Activo".equals(estadoFuncionario)) throw conflicto("La corrección no se puede resolver porque el funcionario ya no está Activo.");
        SolicitudLock solicitud=repository.bloquearSolicitud(id);
        if(solicitud==null) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Solicitud de corrección no encontrada.");
        if(!solicitud.idFuncionario().equals(funcionarioId)) throw conflicto("La asignación cambió mientras se resolvía la corrección.");
        if(!"Pendiente".equals(solicitud.estado())) throw conflicto("La solicitud ya fue resuelta.");
        if(actor==solicitud.idSolicitante()) throw conflicto("Quien solicitó la corrección no puede resolverla.");

        repository.bloquearActivo(solicitud.idActivo());
        List<AsignacionActual> actuales=repository.asignacionesVigentes(solicitud.idActivo());
        if(actuales.size()!=1 || !actuales.getFirst().idAsignacion().equals(solicitud.idAsignacion())
                || !actuales.getFirst().idFuncionario().equals(solicitud.idFuncionario()))
            throw conflicto("La asignación ya no coincide con la solicitud; no se modificó ningún dato.");
        SolicitudBase asignacion=repository.bloquearAsignacion(solicitud.idAsignacion());
        if(asignacion==null) throw conflicto("La asignación asociada ya no existe.");
        validarAsignacion(asignacion,solicitud.idAsignacion());

        boolean aprobar="APROBAR".equals(decision);
        String estado=aprobar?"Aprobada":"Rechazada";
        if(aprobar) {
            if(repository.cerrarAdministrativamente(solicitud.idAsignacion())!=1)
                throw conflicto("La asignación ya no está vigente.");
            if(repository.devolverActivoAStock(solicitud.idActivo())!=1)
                throw conflicto("El activo ya no está asignado; no se completó la corrección.");
        }
        if(repository.resolver(id,estado,actor)!=1) throw conflicto("La solicitud ya fue resuelta.");
        String nota="Corrección administrativa "+(aprobar?"aprobada":"rechazada")
                +"\nMotivo de solicitud: "+solicitud.motivo().trim();
        if(!aprobar) nota+="\nMotivo de rechazo: "+request.motivoRechazo().trim();
        historial.registrarCorreccion(solicitud.idActivo(),actor,solicitud.idFuncionario(),
                solicitud.idAsignacion(),id,nota);
        return new ResolucionDto(id,estado,solicitud.idActivo(),solicitud.idAsignacion());
    }

    @Transactional(readOnly=true)
    public PaginaSolicitudesDto pendientes(int page,int size) { return pagina("Pendiente",page,size); }
    @Transactional(readOnly=true)
    public PaginaSolicitudesDto historial(int page,int size) {
        validarPagina(page,size); long total=repository.contarResueltos();
        int totalPages=(int)((total+size-1)/size);
        return new PaginaSolicitudesDto(repository.listarResueltos(size,(long)page*size),page,size,total,totalPages);
    }

    @Transactional(readOnly=true)
    public HojaVidaDto hojaVida(Integer idActivo) {
        String tipo=activoRepository.tipoComputador(idActivo);
        if(tipo==null) {
            if(!activoRepository.existeActivo(idActivo)) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Activo no encontrado.");
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"La Hoja de Vida RF-ACT-04 está disponible para computadores.");
        }
        return new HojaVidaDto(idActivo,tipo,repository.hojaVida(idActivo));
    }

    private PaginaSolicitudesDto pagina(String estado,int page,int size) {
        validarPagina(page,size); long total=repository.contar(estado);
        return new PaginaSolicitudesDto(repository.listar(estado,size,(long)page*size),page,size,total,(int)((total+size-1)/size));
    }
    private SolicitudDto encontrarSolicitud(Integer id,String estado) {
        SolicitudDto result=repository.obtener(id);
        if(result==null||!estado.equals(result.estado())) throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,"No se pudo leer la solicitud creada.");
        return result;
    }
    private static void validarAsignacion(SolicitudBase row,Integer id) {
        if(!row.idAsignacion().equals(id)||!"Vigente".equals(row.estadoCustodia())
                ||!"Asignado".equals(row.estadoActivo())||row.idBodega()!=null)
            throw conflicto("Solo se puede solicitar corrección para una asignación vigente y consistente.");
    }
    private static void validarPagina(int page,int size) {
        if(page<0||size<1||size>MAX_SIZE) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Paginación inválida.");
    }
    private static ResponseStatusException conflicto(String message) { return new ResponseStatusException(HttpStatus.CONFLICT,message); }
}
