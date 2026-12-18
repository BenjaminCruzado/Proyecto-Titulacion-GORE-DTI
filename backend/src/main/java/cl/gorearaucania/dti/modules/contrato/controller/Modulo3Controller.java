package cl.gorearaucania.dti.modules.contrato.controller;

import cl.gorearaucania.dti.modules.contrato.dto.Modulo3Dtos.*;
import cl.gorearaucania.dti.modules.contrato.service.Modulo3Service;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.security.core.Authentication;
import cl.gorearaucania.dti.security.FuncionarioPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping
@PreAuthorize("hasRole('JefeDTI')")
@Validated
public class Modulo3Controller {
    private final Modulo3Service service;
    public Modulo3Controller(Modulo3Service service){this.service=service;}

    @GetMapping("/api/modulo3/catalogos")
    public Catalogos catalogos(){return new Catalogos(service.estadosLicitacion(),service.tiposContrato(),service.estadosContrato(),
            service.tiposGarantia(),List.of("Vigente","Vencida","Devuelta","Liberada"));}
    @PostMapping("/api/modulo3/proveedores") @ResponseStatus(HttpStatus.CREATED)
    public ProveedorM3Dto crearProveedor(@Valid @RequestBody ProveedorRequest body){return service.crearProveedor(body);}
    public record Catalogos(List<CatalogoEstado> estadosLicitacion,List<CatalogoTipoContrato> tiposContrato,
            List<String> estadosContrato,List<String> tiposGarantia,List<String> estadosGarantia){}
    public record HabilitarRequest(boolean habilitada){}

    @GetMapping("/api/licitaciones")
    public Pagina<Licitacion> licitaciones(@RequestParam(required=false) @Size(max=150) String q,
            @RequestParam(required=false) Integer estado,@RequestParam(required=false) Boolean conContrato,
            @RequestParam(defaultValue="true") boolean habilitada,
            @RequestParam(defaultValue="0") @Min(0) int page,@RequestParam(defaultValue="20") @Min(1) @Max(100) int size){
        return service.listarLicitaciones(q,estado,conContrato,habilitada,page,size);
    }
    @GetMapping("/api/licitaciones/{id}") public Licitacion licitacion(@PathVariable int id){return service.obtenerLicitacion(id);}
    @PostMapping("/api/licitaciones") @ResponseStatus(HttpStatus.CREATED)
    public Licitacion crearLicitacion(@Valid @RequestBody LicitacionRequest body){return service.crearLicitacion(body);}
    @PutMapping("/api/licitaciones/{id}") public Licitacion editarLicitacion(Authentication auth,@PathVariable int id,@Valid @RequestBody LicitacionRequest body,
            @RequestHeader(name="X-Expediente-Lock-Token",required=false) String token,@RequestHeader(name="X-Expediente-Lock-Generation",defaultValue="0") long generation){return service.editarLicitacion(id,body,principal(auth),token,generation);}
    @PutMapping("/api/licitaciones/{id}/habilitada") public Licitacion habilitarLicitacion(@PathVariable int id,@RequestBody HabilitarRequest body){return service.habilitarLicitacion(id,body.habilitada());}

    @GetMapping("/api/contratos")
    public Pagina<Contrato> contratos(@RequestParam(required=false) @Size(max=150) String q,
            @RequestParam(required=false) Integer proveedor,@RequestParam(required=false) Integer tipo,
            @RequestParam(required=false) String estado,@RequestParam(required=false) Integer licitacion,
            @RequestParam(defaultValue="true") boolean habilitada,
            @RequestParam(defaultValue="0") @Min(0) int page,@RequestParam(defaultValue="20") @Min(1) @Max(100) int size){
        return service.listarContratos(q,proveedor,tipo,estado,licitacion,habilitada,page,size);
    }
    @GetMapping("/api/contratos/{id}") public Contrato contrato(@PathVariable int id){return service.obtenerContrato(id);}
    @PostMapping("/api/contratos") @ResponseStatus(HttpStatus.CREATED)
    public Contrato crearContrato(Authentication auth,@Valid @RequestBody ContratoRequest body,
            @RequestHeader(name="X-Expediente-Lock-Token",required=false) String token,@RequestHeader(name="X-Expediente-Lock-Generation",defaultValue="0") long generation){return service.crearContrato(body,principal(auth),token,generation);}
    @PutMapping("/api/contratos/{id}") public Contrato editarContrato(Authentication auth,@PathVariable int id,@Valid @RequestBody ContratoRequest body,
            @RequestHeader(name="X-Expediente-Lock-Token",required=false) String token,@RequestHeader(name="X-Expediente-Lock-Generation",defaultValue="0") long generation){return service.editarContrato(id,body,principal(auth),token,generation);}
    @PutMapping("/api/contratos/{id}/habilitada") public Contrato habilitarContrato(@PathVariable int id,@RequestBody HabilitarRequest body){return service.habilitarContrato(id,body.habilitada());}
    @GetMapping("/api/contratos/{id}/garantias") public List<Garantia> garantias(@PathVariable int id,@RequestParam(defaultValue="true") boolean habilitada){return service.listarGarantias(id,habilitada);}
    @PutMapping("/api/contratos/{id}/garantias/{garantiaId}/habilitada") public Garantia habilitarGarantia(@PathVariable int id,@PathVariable int garantiaId,@RequestBody HabilitarRequest body){return service.habilitarGarantia(id,garantiaId,body.habilitada());}
    @PostMapping("/api/contratos/{id}/garantias") @ResponseStatus(HttpStatus.CREATED)
    public Garantia crearGarantia(@PathVariable int id,@Valid @RequestBody GarantiaRequest body){return service.crearGarantia(id,body);}
    @PutMapping("/api/contratos/{id}/garantias/{garantiaId}")
    public Garantia editarGarantia(@PathVariable int id,@PathVariable int garantiaId,@Valid @RequestBody GarantiaRequest body){return service.editarGarantia(id,garantiaId,body);}

    private static int principal(Authentication auth){if(auth==null||!(auth.getPrincipal() instanceof FuncionarioPrincipal p))throw new org.springframework.web.server.ResponseStatusException(HttpStatus.UNAUTHORIZED);return p.idFuncionario();}
}
