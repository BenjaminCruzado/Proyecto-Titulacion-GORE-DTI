package cl.gorearaucania.dti.modules.contrato.controller;

import cl.gorearaucania.dti.modules.contrato.service.ExpedienteFolderLockService;
import cl.gorearaucania.dti.modules.contrato.service.ExpedienteRegistryService;
import cl.gorearaucania.dti.security.FuncionarioPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/expedientes/{id}/registros")
@PreAuthorize("hasRole('PersonalDTI')")
public class ExpedienteRegistryController {
    private final ExpedienteRegistryService registry;
    private final ExpedienteFolderLockService locks;
    public ExpedienteRegistryController(ExpedienteRegistryService registry,ExpedienteFolderLockService locks){this.registry=registry;this.locks=locks;}

    @GetMapping public ExpedienteRegistryService.FolderRecords records(Authentication auth,@PathVariable long id){return registry.records(principal(auth),id);}

    @PostMapping("/guardar")
    public ExpedienteRegistryService.SaveResult save(Authentication auth,@PathVariable long id,@RequestBody ExpedienteRegistryService.SaveRequest request){
        int employee=principal(auth);
        if(request==null||request.expedienteId()==null||request.expedienteId()!=id)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"El expediente de la solicitud no coincide con la ruta.");
        var result=registry.save(employee,request);
        String folder=locks.folderId(employee,id);if(folder!=null&&request.lockToken()!=null)locks.release(employee,folder,request.lockToken(),request.lockGeneration());
        return result;
    }

    private static int principal(Authentication auth){if(auth==null||!(auth.getPrincipal() instanceof FuncionarioPrincipal p))throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);if(!"PersonalDTI".equals(p.rol())&& !"JefeDTI".equals(p.rol()))throw new ResponseStatusException(HttpStatus.FORBIDDEN);return p.idFuncionario();}
}
