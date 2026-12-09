package cl.gorearaucania.dti.modules.activo.service;

import cl.gorearaucania.dti.modules.activo.dto.ActivoDtos.*;
import cl.gorearaucania.dti.modules.activo.repository.ActivoRepository;
import cl.gorearaucania.dti.modules.activo.repository.ActivoRepository.ActivoRow;
import cl.gorearaucania.dti.security.ActorActual;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import java.sql.SQLException;
import java.util.*;
import java.util.regex.Pattern;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ActivoService {
    private static final int MAX_PAGE_SIZE=100;
    private static final Pattern MAC=Pattern.compile("(?i)^[0-9a-f]{2}([:-])[0-9a-f]{2}\\1[0-9a-f]{2}\\1[0-9a-f]{2}\\1[0-9a-f]{2}\\1[0-9a-f]{2}$");
    private final ActivoRepository repo;
    private final ObjectMapper mapper;
    public ActivoService(ActivoRepository repo,ObjectMapper mapper){this.repo=repo;this.mapper=mapper;}

    @Transactional(readOnly=true)
    public CatalogosDto catalogos(){ return new CatalogosDto(repo.tipos(),repo.categorias(),repo.procesadores(),repo.interfacesCatalogo(),repo.opciones()); }
    @Transactional
    public TipoEquipoDto crearTipo(TipoEquipoRequest request) {
        String nombre=request.nombre().trim();
        if(repo.existeTipoIgnoreCase(nombre))throw conflicto("Ya existe un tipo de equipo con ese nombre.");
        try { return repo.crearTipo(nombre,request.requiereDetallePc(),request.categoriaPredeterminada()); }
        catch(DataIntegrityViolationException ex){throw conflicto("Ya existe un tipo de equipo con ese nombre.");}
    }
    @Transactional
    public ProcesadorDto crearProcesador(ProcesadorRequest request) {
        String marca=request.marca().trim(), familia=request.modeloFamilia().trim();
        if(repo.existeFamiliaProcesadorIgnoreCase(familia))throw conflicto("Ya existe un procesador con esa familia/modelo.");
        try{return repo.crearProcesador(marca,familia,request.modeloEspecifico());}
        catch(DataIntegrityViolationException ex){throw conflicto("Ya existe un procesador con esa familia/modelo.");}
    }
    @Transactional(readOnly=true)
    public PaginaActivosDto stock(String q,Integer tipoId,String categoria,int page,int size){
        pagina(page,size); if(tipoId!=null&&tipoId<1)bad("idTipoEquipo inválido");
        long total=repo.contarStock(q,tipoId,categoria); List<ActivoDto> rows=repo.listarStock(q,tipoId,categoria,size,(long)page*size).stream().map(this::dto).toList();
        return new PaginaActivosDto(rows,page,size,total,(int)((total+size-1)/size));
    }
    @Transactional(readOnly=true)
    public DashboardDto dashboard(){return new DashboardDto(repo.stockTotal(),repo.contarStockPorCategoria(),repo.contarStockPorTipo(),repo.contarStockPorMarca());}
    @Transactional(readOnly=true)
    public ActivoDto obtener(int id){ActivoRow row=repo.obtener(id);if(row==null)throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Activo no encontrado");return dto(row);}

    @Transactional(readOnly=true)
    public boolean serieDisponible(String marca,String numeroSerie,Integer excluirActivoId){
        return !repo.existeNumeroSerie(marca.trim(),numeroSerie.trim(),excluirActivoId);
    }

    @Transactional
    public ActivoDto crear(ActivoRequest r){
        r=normalizarValores(r);
        TipoEquipoDto tipo=repo.tipo(r.idTipoEquipo());
        if(tipo==null)bad("El tipo de equipo seleccionado no existe.");
        validarComun(r,null,false);
        if(tipo.requiereDetallePc() && r.detalleComputador()==null)bad("El tipo seleccionado requiere completar los datos del computador.");
        if(!tipo.requiereDetallePc() && r.detalleComputador()!=null)bad("El tipo seleccionado no admite especificaciones de computador.");
        try {
            Integer id=repo.crear(r);
            if(r.detalleComputador()!=null)repo.guardarDetalle(id,r.detalleComputador());
            repo.reemplazarInterfaces(id,r.interfacesRed());
            repo.registrarInicial(id,ActorActual.idFuncionario());
            return obtener(id);
        } catch(IllegalArgumentException ex){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,ex.getMessage());}
        catch(DataIntegrityViolationException ex){throw conflicto(esDuplicadoSerie(ex)
                ?"Ya existe un activo con esa marca y número de serie."
                :"No se pudo registrar el activo. Verifique la dirección MAC y la consistencia de los datos.");}
    }

    @Transactional
    public ActivoDto editar(int id,ActivoRequest r){
        ActivoRow before=bloquear(id); if("Dado de Baja".equals(before.estado()))throw conflicto("Un activo dado de baja no se puede editar.");
        TipoEquipoDto target=repo.tipo(r.idTipoEquipo());
        if(target==null)bad("El tipo de equipo seleccionado no existe.");
        r=normalizarValores(r);
        repo.bloquearAsignaciones(id); int asignaciones=repo.asignacionesVigentes(id);
        Integer funcionarioActual = asignaciones == 1 ? repo.funcionarioAsignadoVigente(id) : null;
        if(asignaciones>1)throw conflicto("El activo tiene más de una asignación vigente; corrija la inconsistencia antes de editar.");
        if (("Asignado".equals(before.estado()) != (asignaciones == 1)) || (asignaciones == 1 && before.bodega()!=null))
            throw conflicto("El estado, la ubicación y la asignación vigente del activo son inconsistentes. No se modificó ningún dato.");
        validarComun(r,id,asignaciones==1);
        if(asignaciones==1 && !before.tipoId().equals(r.idTipoEquipo()))
            throw conflicto("El tipo de un activo asignado solo puede cambiarse mediante la operación controlada de clasificación.");
        if(asignaciones==1 && !Objects.equals(blank(before.serie()),blank(r.numeroSerie())))throw conflicto("No se puede cambiar el número de serie mientras exista una asignación vigente.");
        List<InterfazDto> interfacesBefore=repo.interfaces(id);
        boolean hadDetails=before.procesadorId()!=null;
        if(target.requiereDetallePc() && r.detalleComputador()==null)bad("El tipo seleccionado requiere completar los datos del computador.");
        if(!target.requiereDetallePc() && !hadDetails && r.detalleComputador()!=null)bad("El tipo seleccionado no admite especificaciones de computador.");
        if(!target.requiereDetallePc() && hadDetails && r.detalleComputador()==null && r.conservarDetalleComputador()==null)
            bad("Indique si desea conservar o eliminar los datos de computador asociados al cambiar el tipo.");
        try {
            repo.actualizar(id,r);
            if(r.detalleComputador()!=null)repo.guardarDetalle(id,r.detalleComputador());
            else if(hadDetails && Boolean.FALSE.equals(r.conservarDetalleComputador()))repo.eliminarDetalle(id);
            repo.reemplazarInterfaces(id,r.interfacesRed());
            ActivoDto after=obtener(id);
            List<Map<String,Object>> changes=cambios(before,after,interfacesBefore,r.interfacesRed(),
                    hadDetails && r.detalleComputador()==null && Boolean.FALSE.equals(r.conservarDetalleComputador()));
            if(!changes.isEmpty())repo.registrarHistorial(id,ActorActual.idFuncionario(),before.bodega(),funcionarioActual,historial(changes,r.comentarioModificacion()));
            return after;
        }catch(IllegalArgumentException ex){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,ex.getMessage());}
        catch(DataIntegrityViolationException ex){throw conflicto(esDuplicadoSerie(ex)
                ?"Ya existe un activo con esa marca y número de serie. No se guardó ningún cambio."
                :"La edición infringe una regla de integridad (MAC o relación técnica). No se guardó ningún cambio.");}
    }

    @Transactional
    public ActivoDto corregirClasificacion(int id,ClasificacionRequest r){
        ActivoRow before=bloquear(id);
        if(!"Asignado".equals(before.estado()) || before.bodega()!=null)throw conflicto("La corrección controlada requiere un activo Asignado sin bodega.");
        repo.bloquearAsignaciones(id); int count=repo.asignacionesVigentes(id);
        if(count!=1)throw conflicto(count==0?"No existe asignación vigente; no se puede corregir la clasificación asignada.":"Hay varias asignaciones vigentes. La inconsistencia debe resolverse antes.");
        TipoEquipoDto target=repo.tipo(r.idTipoEquipo()); if(target==null)bad("El tipo de equipo seleccionado no existe.");
        String categoria=r.categoriaEquipo();
        if(!List.of("Principal","Accesorio").contains(categoria))bad("Categoría inválida.");
        if("Principal".equals(categoria) && blank(before.serie())==null)bad("La categoría Principal requiere número de serie.");
        boolean hadDetails=before.procesadorId()!=null;
        if(target.requiereDetallePc() && r.detalleComputador()==null)bad("El tipo seleccionado requiere sus especificaciones de computador.");
        if(!target.requiereDetallePc() && !hadDetails && r.detalleComputador()!=null)bad("El tipo seleccionado no admite especificaciones de computador.");
        if(!target.requiereDetallePc() && hadDetails && r.detalleComputador()==null && r.conservarDetalleComputador()==null)
            bad("Indique si desea conservar o eliminar los datos de computador asociados al nuevo tipo.");
        List<InterfazDto> interfacesBefore=repo.interfaces(id);
        try{
            repo.actualizarClasificacion(id,r.idTipoEquipo(),categoria);
            if(r.detalleComputador()!=null)repo.guardarDetalle(id,r.detalleComputador());
            else if(hadDetails && Boolean.FALSE.equals(r.conservarDetalleComputador()))repo.eliminarDetalle(id);
            ActivoDto after=obtener(id);
            List<Map<String,Object>> changes=cambiosClasificacion(before,after,hadDetails && r.detalleComputador()==null && Boolean.FALSE.equals(r.conservarDetalleComputador()));
            if(!changes.isEmpty())repo.registrarHistorial(id,ActorActual.idFuncionario(),before.bodega(),repo.funcionarioAsignadoVigente(id),historial(changes,r.comentario()));
            return after;
        }catch(IllegalArgumentException ex){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,ex.getMessage());}
        catch(DataIntegrityViolationException ex){throw conflicto("La clasificación seleccionada no es compatible con los datos asociados. No se modificó el activo.");}
    }

    private void validarComun(ActivoRequest r,Integer except,boolean asignado){
        TipoEquipoDto tipo=repo.tipo(r.idTipoEquipo());if(tipo==null)bad("El tipo de equipo seleccionado no existe.");
        if(!List.of("Principal","Accesorio").contains(r.categoriaEquipo()))bad("Categoría inválida.");
        String serie=blank(r.numeroSerie());
        if("Principal".equals(r.categoriaEquipo())&&serie==null)bad("El número de serie es obligatorio para equipos Principales.");
        if(serie!=null&&repo.existeNumeroSerie(r.marca().trim(),serie,except))throw conflicto("Ya existe un activo con esa marca y número de serie.");
        if(r.detalleComputador()!=null&&!tipo.requiereDetallePc()&&except==null)bad("El tipo seleccionado no admite especificaciones de computador.");
        if("Accesorio".equals(r.categoriaEquipo()) && !r.interfacesRed().isEmpty())bad("Los activos de categoría Accesorio no pueden tener interfaces de red.");
        validarInterfaces(r.interfacesRed());
    }
    private ActivoRequest normalizarValores(ActivoRequest r){
        DetalleRequest d=r.detalleComputador();
        if(d!=null)d=new DetalleRequest(d.idProcesador(),d.memoriaRamGb(),d.almacenamientoDisco(),
                valorCanonico("sistemaOperativo",d.sistemaOperativo()),valorCanonico("versionSo",d.versionSo()),valorCanonico("antivirus",d.antivirus()));
        return new ActivoRequest(r.idTipoEquipo(),r.categoriaEquipo(),valorCanonico("marca",r.marca()),
                valorCanonico("modelo",r.modelo()),r.numeroSerie(),r.identificadorVisual(),r.fechaIngreso(),d,
                r.interfacesRed(),r.comentarioModificacion(),r.conservarDetalleComputador());
    }
    private String valorCanonico(String campo,String valor){if(valor==null||valor.isBlank())return valor;String canonical=repo.valorCanonico(campo,valor);return canonical==null?valor.trim():canonical;}
    private void validarInterfaces(List<InterfazRequest> rows){
        Set<String> macs=new HashSet<>();Set<String> tipos=new HashSet<>(repo.interfacesCatalogo());
        for(InterfazRequest i:rows){if(!tipos.contains(i.tipoInterfaz()))bad("Tipo de interfaz inválido: "+i.tipoInterfaz());String mac=blank(i.direccionMac());if(mac!=null){if(!MAC.matcher(mac).matches())bad("La dirección MAC debe tener un formato válido.");String canonical=mac.replace('-',':').toLowerCase(Locale.ROOT);if(!macs.add(canonical))bad("La lista contiene direcciones MAC duplicadas.");}}
    }
    private List<Map<String,Object>> cambios(ActivoRow b,ActivoDto a,List<InterfazDto> prev,List<InterfazRequest> next,boolean removeDetail){
        List<Map<String,Object>> out=cambiosClasificacion(b,a,removeDetail);
        change(out,"marca","Marca",b.marca(),a.marca());change(out,"modelo","Modelo",b.modelo(),a.modelo());change(out,"numeroSerie","Número de serie",b.serie(),a.numeroSerie());change(out,"identificadorVisual","Identificador visual",b.identificadorVisual(),a.identificadorVisual());change(out,"fechaIngreso","Fecha de ingreso",b.fecha(),a.fechaIngreso());
        Map<Integer,InterfazDto> old=new LinkedHashMap<>();prev.forEach(x->old.put(x.idInterfaz(),x));Set<Integer> used=new HashSet<>();
        for(InterfazRequest n:next){if(n.idInterfaz()==null){out.add(changeMap("interfacesRed","Interfaz agregada",null,Map.of("tipo",n.tipoInterfaz(),"mac",nullSafe(n.direccionMac()),"ip",nullSafe(n.direccionIp()))));continue;}used.add(n.idInterfaz());InterfazDto o=old.get(n.idInterfaz());if(o!=null){Map<String,Object> ov=interfazMap(o),nv=interfazMap(n);if(!ov.equals(nv))out.add(changeMap("interfacesRed","Interfaz modificada #"+n.idInterfaz(),ov,nv));}}
        for(InterfazDto o:prev)if(!used.contains(o.idInterfaz()))out.add(changeMap("interfacesRed","Interfaz eliminada #"+o.idInterfaz(),interfazMap(o),null));
        return out;
    }
    private List<Map<String,Object>> cambiosClasificacion(ActivoRow b,ActivoDto a,boolean removeDetail){List<Map<String,Object>> out=new ArrayList<>();change(out,"tipoEquipo","Tipo de equipo",b.tipo(),a.tipoEquipo());change(out,"categoriaEquipo","Categoría",b.categoria(),a.categoriaEquipo());if(removeDetail&&b.procesadorId()!=null)out.add(changeMap("detalleComputador","Especificaciones de computador eliminadas",detalleCompletoMap(b),null));else addDetailChanges(out,b,a);return out;}
    private void addDetailChanges(List<Map<String,Object>> out,ActivoRow b,ActivoDto a){DetalleComputadorDto n=a.detalleComputador();change(out,"procesador","Procesador",detailMap(b).get("procesador"),n==null?null:Map.of("id",n.idProcesador(),"marca",nullSafe(n.marcaProcesador()),"familia",nullSafe(n.modeloFamiliaProcesador()),"modeloEspecifico",nullSafe(n.modeloEspecificoProcesador())));change(out,"memoriaRamGb","Memoria RAM",b.ram(),n==null?null:n.memoriaRamGb());change(out,"almacenamientoDisco","Almacenamiento",b.disco(),n==null?null:n.almacenamientoDisco());change(out,"sistemaOperativo","Sistema operativo",b.so(),n==null?null:n.sistemaOperativo());change(out,"versionSo","Versión del sistema operativo",b.version(),n==null?null:n.versionSo());change(out,"antivirus","Antivirus",b.antivirus(),n==null?null:n.antivirus());}
    private static Map<String,Object> detailMap(ActivoRow b){if(b.procesadorId()==null)return Map.of();Map<String,Object> m=new LinkedHashMap<>();m.put("id",b.procesadorId());m.put("marca",b.procesadorMarca());m.put("familia",b.procesadorFamilia());m.put("modeloEspecifico",b.procesadorEspecifico());return m;}
    private static Map<String,Object> detalleCompletoMap(ActivoRow b){Map<String,Object> m=new LinkedHashMap<>(detailMap(b));m.put("memoriaRamGb",b.ram());m.put("almacenamientoDisco",b.disco());m.put("sistemaOperativo",b.so());m.put("versionSo",b.version());m.put("antivirus",b.antivirus());return m;}
    private static Map<String,Object> interfazMap(InterfazDto x){return Map.of("tipo",x.tipoInterfaz(),"mac",nullSafe(x.direccionMac()),"ip",nullSafe(x.direccionIp()));}
    private static Map<String,Object> interfazMap(InterfazRequest x){return Map.of("tipo",x.tipoInterfaz(),"mac",nullSafe(x.direccionMac()),"ip",nullSafe(x.direccionIp()));}
    private static void change(List<Map<String,Object>> out,String field,String label,Object old,Object next){if(!Objects.equals(old,next))out.add(changeMap(field,label,old,next));}
    private static Map<String,Object> changeMap(String field,String label,Object old,Object next){Map<String,Object> m=new LinkedHashMap<>();m.put("campo",field);m.put("etiqueta",label);m.put("valorAnterior",old);m.put("valorNuevo",next);return m;}
    private String historial(List<Map<String,Object>> changes,String comment){Map<String,Object> body=new LinkedHashMap<>();body.put("cambios",changes);if(blank(comment)!=null)body.put("comentario",comment.trim());try{return mapper.writeValueAsString(body);}catch(JacksonException e){throw new IllegalStateException("No se pudo registrar el detalle de modificación",e);}}
    private ActivoRow bloquear(int id){if(id<1)bad("idActivo inválido");ActivoRow row=repo.bloquear(id);if(row==null)throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Activo no encontrado");return row;}
    private ActivoDto dto(ActivoRow r){DetalleComputadorDto d=r.procesadorId()==null?null:new DetalleComputadorDto(r.procesadorId(),r.procesadorMarca(),r.procesadorFamilia(),r.procesadorEspecifico(),r.ram(),r.disco(),r.so(),r.version(),r.antivirus());return new ActivoDto(r.id(),r.identificadorVisual(),r.tipoId(),r.tipo(),r.requiere(),r.categoria(),r.marca(),r.modelo(),r.serie(),r.estado(),r.fecha(),r.bodega(),r.nombreBodega(),d,repo.interfaces(r.id()));}
    private static String blank(String x){return x==null||x.isBlank()?null:x.trim();}private static String nullSafe(String x){return x==null?"":x;}
    private static void pagina(int p,int s){if(p<0||s<1||s>MAX_PAGE_SIZE)bad("Paginación inválida.");}
    private static boolean esDuplicadoSerie(DataIntegrityViolationException exception){
        for(Throwable cause=exception;cause!=null;cause=cause.getCause())
            if(cause instanceof SQLException sql && "23505".equals(sql.getSQLState())
                    && sql.getMessage()!=null && sql.getMessage().contains("uq_activo_marca_numero_serie_no_nulo"))return true;
        return false;
    }
    private static void bad(String m){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,m);}private static ResponseStatusException conflicto(String m){return new ResponseStatusException(HttpStatus.CONFLICT,m);}
}
