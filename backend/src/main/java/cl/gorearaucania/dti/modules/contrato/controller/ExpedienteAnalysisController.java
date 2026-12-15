package cl.gorearaucania.dti.modules.contrato.controller;

import cl.gorearaucania.dti.modules.contrato.service.ExpedienteAnalysisService;
import cl.gorearaucania.dti.security.FuncionarioPrincipal;
import tools.jackson.databind.JsonNode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.beans.factory.annotation.Autowired;

@RestController
@RequestMapping("/api/expedientes")
@PreAuthorize("hasRole('PersonalDTI')")
public class ExpedienteAnalysisController {
    private final ExpedienteAnalysisService service;
    private cl.gorearaucania.dti.modules.contrato.service.ExpedienteFolderLockService folderLocks;
    public ExpedienteAnalysisController(ExpedienteAnalysisService service){this.service=service;}
    @Autowired public void setFolderLocks(cl.gorearaucania.dti.modules.contrato.service.ExpedienteFolderLockService locks){this.folderLocks=locks;}

    @GetMapping public List<JsonNode> expedientes(Authentication auth){return service.expedientes(principal(auth).idFuncionario());}
    @GetMapping("/{id}/historial") public List<JsonNode> historial(Authentication auth,@PathVariable long id){return service.history(principal(auth).idFuncionario(),id);}
    @GetMapping("/{id}/procesos") public List<JsonNode> procesos(Authentication auth,@PathVariable long id){return service.processes(principal(auth).idFuncionario(),id);}
    @PostMapping("/{id}/documentos/{fileId}/asociar") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void asociar(Authentication auth,@PathVariable long id,@PathVariable String fileId,@Valid @RequestBody AssociateRequest request){service.associate(principal(auth).idFuncionario(),id,fileId,request.processId());}
    @PostMapping("/analisis") @ResponseStatus(HttpStatus.ACCEPTED)
    public ExpedienteAnalysisService.AnalysisStarted analizar(Authentication auth,@Valid @RequestBody StartRequest request){
        return service.analyze(principal(auth).idFuncionario(),request.jobId());
    }
    @GetMapping("/analisis/{id}") public ExpedienteAnalysisService.AnalysisProgress estado(Authentication auth,@PathVariable UUID id){
        return service.status(principal(auth).idFuncionario(),id);
    }
    @PostMapping("/analisis/{id}/reintentar") @ResponseStatus(HttpStatus.ACCEPTED)
    public ExpedienteAnalysisService.AnalysisStarted reintentar(Authentication auth,@PathVariable UUID id){
        return service.retry(principal(auth).idFuncionario(),id);
    }
    @GetMapping("/analisis/{id}/propuestas") public List<JsonNode> propuestas(Authentication auth,@PathVariable UUID id){
        return service.proposals(principal(auth).idFuncionario(),id);
    }
    @GetMapping("/analisis/{id}/resultado-ia") public JsonNode resultadoIa(Authentication auth,@PathVariable UUID id){return service.aiResult(principal(auth).idFuncionario(),id);}
    @GetMapping("/analisis/comparacion/versiones") public JsonNode comparar(Authentication auth,@RequestParam UUID anterior,@RequestParam UUID actual){return service.compareAnalyses(principal(auth).idFuncionario(),anterior,actual);}
    @GetMapping("/analisis/{id}/documentos") public List<JsonNode> documentos(Authentication auth,@PathVariable UUID id){return service.analysisDocuments(principal(auth).idFuncionario(),id);}
    @GetMapping("/analisis/{id}/catalogo") public JsonNode catalogo(Authentication auth,@PathVariable UUID id){return service.catalogManifest(principal(auth).idFuncionario(),id);}
    @GetMapping("/analisis/{id}/errores") public List<cl.gorearaucania.dti.modules.contrato.service.ExpedienteAnalysisErrorStore.ErrorView> errores(Authentication auth,@PathVariable UUID id){
        return service.errors(principal(auth).idFuncionario(),id);
    }
    @PostMapping("/analisis/{id}/confirmar") public List<JsonNode> confirmar(Authentication auth,@PathVariable UUID id,@RequestBody List<ExpedienteAnalysisService.ConfirmItem> items,
            @RequestHeader(name="X-Expediente-Lock-Token",required=false) String token,@RequestHeader(name="X-Expediente-Lock-Generation",defaultValue="0") long generation){
        var p=principal(auth);if(folderLocks!=null)folderLocks.requireRunLease(id,p.idFuncionario(),token,generation);return service.confirm(p.idFuncionario(),id,items);
    }
    @PatchMapping("/propuestas/{id}") public JsonNode revisar(Authentication auth,@PathVariable UUID id,@Valid @RequestBody ReviewRequest request){
        return service.review(principal(auth).idFuncionario(),id,request.decision(),request.datos());
    }
    @GetMapping("/propuestas/{id}/historial-cambios") public List<JsonNode> historialCambios(Authentication auth,@PathVariable UUID id){
        return service.changeHistory(principal(auth).idFuncionario(),id);
    }
    private static FuncionarioPrincipal principal(Authentication auth){
        if(auth==null||!(auth.getPrincipal() instanceof FuncionarioPrincipal p))throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Inicia sesión para acceder a expedientes.");
        if(!"PersonalDTI".equals(p.rol()) && !"JefeDTI".equals(p.rol()))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Esta funcionalidad requiere rol PersonalDTI o JefeDTI.");
        return p;
    }
    public record StartRequest(@NotBlank @Size(max=36) String jobId){}
    public record ReviewRequest(@NotBlank String decision, JsonNode datos){}
    public record AssociateRequest(long processId){}
}
