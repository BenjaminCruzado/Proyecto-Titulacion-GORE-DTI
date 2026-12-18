package cl.gorearaucania.dti.modules.contrato.controller;

import cl.gorearaucania.dti.modules.contrato.dto.Modulo3Dtos.*;
import cl.gorearaucania.dti.modules.contrato.service.Modulo3AlertService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/alertas")
@PreAuthorize("hasRole('JefeDTI')")
@Validated
public class Modulo3AlertController {
    private final Modulo3AlertService service;
    public Modulo3AlertController(Modulo3AlertService service){this.service=service;}
    @GetMapping public Pagina<Alerta> listar(@RequestParam(required=false) String categoria,@RequestParam(required=false) String tipo,
            @RequestParam(required=false) String estado,@RequestParam(defaultValue="0") @Min(0) int page,
            @RequestParam(defaultValue="20") @Min(1) @Max(100) int size){service.sincronizar();return service.listar(categoria,tipo,estado,page,size);}
    @GetMapping("/configuracion") public ConfiguracionAlertas configuracion(){return service.configuracion();}
    @PutMapping("/configuracion") public ConfiguracionAlertas actualizar(@RequestBody ConfiguracionAlertasRequest body){return service.actualizarConfiguracion(body);}
    @GetMapping("/resumen") public ResumenAlertas resumen(){service.sincronizar();return service.resumen();}
    @PostMapping("/{id}/revisada") @ResponseStatus(HttpStatus.NO_CONTENT) public void revisar(@PathVariable long id){service.revisar(id);}
    @PostMapping("/{id}/resolver") @ResponseStatus(HttpStatus.NO_CONTENT) public void resolver(@PathVariable long id,@RequestBody(required=false) ResolverAlertaRequest body){service.resolver(id,body==null?null:body.nota());}
}
