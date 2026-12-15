package cl.gorearaucania.dti.modules.contrato.controller;

import cl.gorearaucania.dti.modules.contrato.service.ExpedienteFolderLockService;
import cl.gorearaucania.dti.security.FuncionarioPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/expedientes/{id}/bloqueo")
@PreAuthorize("hasRole('PersonalDTI')")
public class ExpedienteFolderLockController {
    private final ExpedienteFolderLockService locks;
    public ExpedienteFolderLockController(ExpedienteFolderLockService locks){this.locks=locks;}

    @GetMapping public ExpedienteFolderLockService.LockState status(Authentication auth,@PathVariable long id){return locks.status(principal(auth),id);}
    @PostMapping public ExpedienteFolderLockService.LockState acquire(Authentication auth,@PathVariable long id){return locks.acquire(principal(auth),id);}
    @PutMapping public ExpedienteFolderLockService.LockState renew(Authentication auth,@PathVariable long id,@RequestBody LeaseRequest request){
        return locks.renew(principal(auth),locks.folderId(principal(auth),id),request.token(),request.generacion());
    }
    @DeleteMapping @ResponseStatus(HttpStatus.NO_CONTENT)
    public void release(Authentication auth,@PathVariable long id,@RequestBody LeaseRequest request){
        locks.release(principal(auth),locks.folderId(principal(auth),id),request.token(),request.generacion());
    }
    @PostMapping("/liberar") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void releasePost(Authentication auth,@PathVariable long id,@RequestBody LeaseRequest request){
        locks.release(principal(auth),locks.folderId(principal(auth),id),request.token(),request.generacion());
    }
    private static int principal(Authentication auth){if(auth==null||!(auth.getPrincipal() instanceof FuncionarioPrincipal p))throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);if(!"PersonalDTI".equals(p.rol())&& !"JefeDTI".equals(p.rol()))throw new ResponseStatusException(HttpStatus.FORBIDDEN);return p.idFuncionario();}
    public record LeaseRequest(String token,long generacion){}
}
