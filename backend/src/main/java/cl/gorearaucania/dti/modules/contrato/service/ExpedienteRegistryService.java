package cl.gorearaucania.dti.modules.contrato.service;

import cl.gorearaucania.dti.modules.contrato.dto.Modulo3Dtos.Contrato;
import cl.gorearaucania.dti.modules.contrato.dto.Modulo3Dtos.ContratoRequest;
import cl.gorearaucania.dti.modules.contrato.dto.Modulo3Dtos.Licitacion;
import cl.gorearaucania.dti.modules.contrato.dto.Modulo3Dtos.LicitacionRequest;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import cl.gorearaucania.dti.modules.contrato.repository.JpaNativeQueryExecutor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Transaction boundary for the selected official records of one analysis folder. */
@Service
public class ExpedienteRegistryService {
    private final JpaNativeQueryExecutor jpa;
    private final ObjectMapper mapper;
    private final Modulo3Service modulo3;
    private final ExpedienteFolderLockService locks;
    private final ExpedienteAnalysisService analyses;

    public ExpedienteRegistryService(JpaNativeQueryExecutor jpa,ObjectMapper mapper,Modulo3Service modulo3,
            ExpedienteFolderLockService locks,ExpedienteAnalysisService analyses){
        this.jpa=jpa;this.mapper=mapper;this.modulo3=modulo3;this.locks=locks;this.analyses=analyses;
    }

    @Transactional(readOnly=true)
    public FolderRecords records(Integer employeeId,long expeditionId){
        String folder=folder(employeeId,expeditionId);
        List<Licitacion> licenses=jpa.query("SELECT l.id_licitacion FROM licitacion l JOIN expediente_licitacion e ON e.id_expediente=l.id_expediente_origen WHERE e.drive_folder_id=? ORDER BY l.id_licitacion",
                (rs,n)->modulo3.obtenerLicitacion(rs.getInt(1)),folder);
        List<Contrato> contracts=jpa.query("""
                SELECT DISTINCT c.id_contrato FROM contrato c
                LEFT JOIN expediente_licitacion direct ON direct.id_expediente=c.id_expediente_origen
                LEFT JOIN contrato origen ON origen.id_contrato=c.id_contrato_origen
                LEFT JOIN expediente_licitacion parent ON parent.id_expediente=origen.id_expediente_origen
                LEFT JOIN licitacion l ON l.id_licitacion=c.id_licitacion
                LEFT JOIN expediente_licitacion tender ON tender.id_expediente=l.id_expediente_origen
                WHERE ? IN (direct.drive_folder_id,parent.drive_folder_id,tender.drive_folder_id)
                ORDER BY c.id_contrato
                """,
                (rs,n)->modulo3.obtenerContrato(rs.getInt(1)),folder);
        return new FolderRecords(expeditionId,folder,licenses,contracts,locks.statusForFolder(folder,employeeId));
    }

    @Transactional
    public SaveResult save(Integer employeeId,SaveRequest request){
        if(request==null||request.expedienteId()==null)throw bad("Selecciona un expediente.");
        String folder=folder(employeeId,request.expedienteId());
        locks.requireLease(folder,employeeId,request.lockToken(),request.lockGeneration());
        if(request.licitacion()==null&&(request.contratos()==null||request.contratos().isEmpty()))throw bad("Selecciona al menos una licitación o contrato para guardar.");
        if(request.analisisId()!=null){Boolean same=jpa.queryForObject("SELECT EXISTS(SELECT 1 FROM expediente_analisis a JOIN expediente_licitacion e USING(id_expediente) WHERE a.id_analisis=? AND a.id_expediente=? AND e.id_funcionario_registro=?)",Boolean.class,request.analisisId(),request.expedienteId(),employeeId);if(!Boolean.TRUE.equals(same))throw new ResponseStatusException(HttpStatus.NOT_FOUND,"El análisis no pertenece a este expediente.");}

        Licitacion license=null;
        if(request.licitacion()!=null){
            LicitacionSave selected=request.licitacion();if(selected.datos()==null)throw bad("Faltan los datos de la licitación seleccionada.");
            Integer linkedTenders=jpa.queryForObject("SELECT COUNT(*) FROM licitacion l JOIN expediente_licitacion e ON e.id_expediente=l.id_expediente_origen WHERE e.drive_folder_id=?",Integer.class,folder);
            if(selected.id()==null&&linkedTenders!=null&&linkedTenders>0)throw new ResponseStatusException(HttpStatus.CONFLICT,"Esta carpeta ya tiene una licitación oficial. Selecciona ese registro para editarlo.");
            String folderUrl=jpa.queryForObject("SELECT url_expediente FROM expediente_licitacion WHERE id_expediente=?",String.class,request.expedienteId());
            LicitacionRequest data=withFolderUrl(selected.datos(),folderUrl);
            if(selected.id()==null)license=modulo3.crearLicitacionExpediente(data,request.expedienteId());
            else {requireSameFolder(locks.folderForLicitacion(selected.id()),folder,"La licitación no pertenece a esta carpeta.");license=modulo3.editarLicitacion(selected.id(),data);}
        }

        List<ContratoSave> pending=new ArrayList<>(request.contratos()==null?List.of():request.contratos());
        Set<String> localKeys=new HashSet<>();for(ContratoSave c:pending)if(c.claveLocal()!=null&&!c.claveLocal().isBlank()&&!localKeys.add(c.claveLocal()))throw bad("Las claves locales de contrato deben ser únicas.");
        Map<String,Integer> savedLocal=new HashMap<>();List<Contrato> savedContracts=new ArrayList<>();
        while(!pending.isEmpty()){
            boolean progressed=false;
            for(var iterator=pending.iterator();iterator.hasNext();){
                ContratoSave selected=iterator.next();if(selected.datos()==null)throw bad("Faltan los datos de uno de los contratos seleccionados.");
                Integer origin=selected.datos().idContratoOrigen();
                if(selected.contratoOrigenLocal()!=null&&!selected.contratoOrigenLocal().isBlank()){
                    origin=savedLocal.get(selected.contratoOrigenLocal());if(origin==null){if(localKeys.contains(selected.contratoOrigenLocal()))continue;throw bad("El contrato de origen indicado no está seleccionado.");}
                }
                Integer tender=selected.datos().idLicitacion();
                if(selected.usarLicitacionSeleccionada()){
                    if(license==null)throw bad("El contrato indica una licitación de esta operación, pero no se guardó una licitación.");
                    tender=license.id();
                }
                if(tender!=null){String target=locks.folderForLicitacion(tender);if(target!=null&&!folder.equals(target))throw new ResponseStatusException(HttpStatus.CONFLICT,"No se pueden relacionar registros de carpetas distintas en una operación.");}
                if(origin!=null){String target=locks.folderForContrato(origin);if(target!=null&&!folder.equals(target))throw new ResponseStatusException(HttpStatus.CONFLICT,"No se pueden relacionar contratos de carpetas distintas en una operación.");if(selected.datos().tipoRelacionOrigen()==null||selected.datos().tipoRelacionOrigen().isBlank())throw bad("Selecciona si el contrato relacionado corresponde a renovación, revalidación u otra relación.");}
                ContratoRequest data=withRelations(selected.datos(),tender,origin);
                Contrato saved;
                if(selected.id()==null)saved=modulo3.crearContratoExpediente(data,request.expedienteId());
                else {requireSameFolder(locks.folderForContrato(selected.id()),folder,"El contrato no pertenece a esta carpeta.");saved=modulo3.editarContrato(selected.id(),data);saved=modulo3.asociarContratoExpediente(saved.id(),request.expedienteId());}
                if(selected.claveLocal()!=null&&!selected.claveLocal().isBlank())savedLocal.put(selected.claveLocal(),saved.id());
                savedContracts.add(saved);iterator.remove();progressed=true;
            }
            if(!progressed)throw bad("Las relaciones entre contratos contienen un ciclo o una referencia sin resolver.");
        }

        long saveId=jpa.queryForObject("INSERT INTO expediente_resultado_guardado(id_expediente,id_analisis,id_funcionario) VALUES (?,?,?) RETURNING id_guardado",Long.class,
                request.expedienteId(),request.analisisId(),employeeId);
        if(license!=null)storeFinal(saveId,request.analisisId(),"LICITACION",license.id(),mapper.valueToTree(license),request.licitacion().trazabilidadIa());
        for(int i=0;i<savedContracts.size();i++){
            Contrato saved=savedContracts.get(i);ContratoSave source=request.contratos().stream().filter(x->x.id()!=null?x.id()==saved.id():x.claveLocal()!=null&&saved.id().equals(savedLocal.get(x.claveLocal()))).findFirst().orElse(null);
            storeFinal(saveId,request.analisisId(),"CONTRATO",saved.id(),mapper.valueToTree(saved),source==null?null:source.trazabilidadIa());
        }
        return new SaveResult(saveId,license,savedContracts);
    }

    private void storeFinal(long saveId,UUID analysisId,String type,int id,JsonNode value,JsonNode trace){
        validateTrace(analysisId,type,trace);
        jpa.update("INSERT INTO expediente_resultado_guardado_registro(id_guardado,tipo_registro,id_licitacion,id_contrato,datos_finales,trazabilidad_ia) VALUES (?,?,?, ?,CAST(? AS jsonb),CAST(? AS jsonb))",
                saveId,type,"LICITACION".equals(type)?id:null,"CONTRATO".equals(type)?id:null,value.toString(),trace==null?"{}":trace.toString());
    }
    void validateTrace(UUID analysisId,String type,JsonNode trace){
        if(trace==null||trace.isNull()||trace.isEmpty())return;
        if(analysisId==null)throw bad("No se puede referenciar IA sin indicar la versión del análisis.");
        if(!trace.isObject())throw bad("La trazabilidad IA debe ser un objeto por campo.");
        trace.properties().forEach(field->{
            JsonNode reference=field.getValue();
            if(!reference.isObject()||!reference.path("proposalId").isTextual())throw bad("Cada campo con origen IA debe indicar su propuesta.");
            UUID proposal;try{proposal=UUID.fromString(reference.path("proposalId").asText());}catch(Exception e){throw bad("Identificador de propuesta inválido en la trazabilidad.");}
            String stored=jpa.query("SELECT datos::text FROM expediente_propuesta WHERE id_propuesta=? AND id_analisis=? AND tipo=? AND es_consolidada=TRUE",rs->rs.next()?rs.getString(1):null,proposal,analysisId,type);
            if(stored==null)throw bad("La propuesta indicada no corresponde al tipo de registro.");
            JsonNode fieldData;try{fieldData=mapper.readTree(stored).path("campos").path(field.getKey());}catch(Exception e){throw bad("No fue posible validar la referencia de IA.");}
            JsonNode alternatives=fieldData.path("alternativas");
            if(!alternatives.isArray()||alternatives.isEmpty())throw bad("El campo indicado no tiene alternativas de IA.");
            // Older clients only sent the proposal ID. New clients also identify the chosen value and citations.
            if(!reference.has("valorSugerido"))return;
            JsonNode chosen=null;for(JsonNode alternative:alternatives)if(alternative.path("valor").equals(reference.path("valorSugerido"))){chosen=alternative;break;}
            if(chosen==null)throw bad("El valor citado no pertenece a la propuesta de IA indicada.");
            JsonNode cited=reference.path("evidencias");if(!cited.isArray()||cited.isEmpty())throw bad("La alternativa de IA debe conservar sus evidencias.");
            for(JsonNode citation:cited){boolean found=false;for(JsonNode original:chosen.path("evidencias"))if(original.equals(citation)){found=true;break;}if(!found)throw bad("La evidencia citada no pertenece a la alternativa seleccionada.");}
        });
    }
    private String folder(Integer employeeId,long expeditionId){String value=jpa.query("SELECT drive_folder_id FROM expediente_licitacion WHERE id_expediente=? AND id_funcionario_registro=?",rs->rs.next()?rs.getString(1):null,expeditionId,employeeId);if(value==null)throw new ResponseStatusException(HttpStatus.NOT_FOUND,"No existe el expediente para este funcionario.");return value;}
    private static void requireSameFolder(String actual,String expected,String message){if(actual==null||!actual.equals(expected))throw new ResponseStatusException(HttpStatus.CONFLICT,message);}
    private static ContratoRequest withRelations(ContratoRequest x,Integer tender,Integer origin){return new ContratoRequest(x.numeroContrato(),x.nombreContrato(),x.idTipoContrato(),x.idProveedor(),x.montoTotal(),x.fechaInicio(),x.fechaTermino(),tender,origin,x.permiteRenovacion(),x.diasAlertaContrato(),x.estadoContrato(),origin==null?null:x.tipoRelacionOrigen());}
    private static LicitacionRequest withFolderUrl(LicitacionRequest x,String url){return new LicitacionRequest(x.numeroLicitacionId(),x.nombreLicitacion(),x.idEstadoLicitacion(),url,x.fechaPublicacion(),x.fechaCierre(),x.fechaAdjudicacion(),x.fechaResolucionAdjudicacion(),x.numeroResolucionAdjudicacion(),x.presupuestoEstimado(),x.montoAdjudicado());}
    private static ResponseStatusException bad(String message){return new ResponseStatusException(HttpStatus.BAD_REQUEST,message);}

    public record LicitacionSave(Integer id,LicitacionRequest datos,JsonNode trazabilidadIa){}
    public record ContratoSave(Integer id,String claveLocal,String contratoOrigenLocal,boolean usarLicitacionSeleccionada,ContratoRequest datos,JsonNode trazabilidadIa){}
    public record SaveRequest(Long expedienteId,UUID analisisId,String lockToken,long lockGeneration,LicitacionSave licitacion,List<ContratoSave> contratos){}
    public record FolderRecords(long expedienteId,String driveFolderId,List<Licitacion> licitaciones,List<Contrato> contratos,ExpedienteFolderLockService.LockState bloqueo){}
    public record SaveResult(long idGuardado,Licitacion licitacion,List<Contrato> contratos){}
}
