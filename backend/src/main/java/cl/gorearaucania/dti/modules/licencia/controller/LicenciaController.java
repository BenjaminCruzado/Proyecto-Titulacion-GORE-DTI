package cl.gorearaucania.dti.modules.licencia.controller;

import cl.gorearaucania.dti.modules.licencia.dto.LicenciaDtos.*;
import cl.gorearaucania.dti.modules.licencia.service.LicenciaService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/licencias")
@Validated
public class LicenciaController {
    private final LicenciaService service;
    public LicenciaController(LicenciaService service){this.service=service;}

    @GetMapping public PaginaDto<LicenciaDto> listar(@RequestParam(required=false) String q,
            @RequestParam(required=false) String software,@RequestParam(required=false) @Positive Integer proveedorId,
            @RequestParam(required=false) String tipo,@RequestParam(required=false) String estado,
            @RequestParam(defaultValue="0") @Min(0) int page,@RequestParam(defaultValue="20") @Min(1) @Max(100) int size){
        return service.listar(q,software,proveedorId,tipo,estado,page,size);
    }
    @GetMapping("/inactivas") public PaginaDto<LicenciaDto> inactivas(@RequestParam(required=false) String q,
            @RequestParam(required=false) String software,@RequestParam(required=false) @Positive Integer proveedorId,
            @RequestParam(required=false) String tipo,@RequestParam(required=false) String estado,
            @RequestParam(defaultValue="0") @Min(0) int page,@RequestParam(defaultValue="20") @Min(1) @Max(100) int size){
        return service.inactivas(q,software,proveedorId,tipo,estado,page,size);
    }
    @GetMapping("/alertas") public PaginaDto<LicenciaDto> alertas(@RequestParam(defaultValue="0") @Min(0) int page,
            @RequestParam(defaultValue="20") @Min(1) @Max(100) int size){return service.alertas(page,size);}
    @GetMapping("/{id}") public LicenciaDto obtener(@PathVariable @Positive Integer id){return service.obtener(id);}
    @GetMapping("/{id}/historial") public PaginaDto<EventoHistorialDto> historial(@PathVariable @Positive Integer id,
            @RequestParam(defaultValue="0") @Min(0) int page,@RequestParam(defaultValue="20") @Min(1) @Max(100) int size){return service.historial(id,page,size);}
    @PostMapping public LicenciaDto crear(@Valid @RequestBody CrearLicenciaRequest request){return service.crear(request);}
    @PutMapping("/{id}") public LicenciaDto editar(@PathVariable @Positive Integer id,@Valid @RequestBody EditarLicenciaRequest request){return service.editar(id,request);}
    @PostMapping("/{id}/renovacion") public LicenciaDto renovar(@PathVariable @Positive Integer id,@Valid @RequestBody RenovarLicenciaRequest request){return service.renovar(id,request);}
    @PostMapping("/{id}/reactivacion") public LicenciaDto reactivar(@PathVariable @Positive Integer id,@Valid @RequestBody RenovarLicenciaRequest request){return service.reactivar(id,request);}
    @PostMapping("/{id}/inactivacion") public LicenciaDto inactivar(@PathVariable @Positive Integer id,@Valid @RequestBody InactivarLicenciaRequest request){return service.inactivar(id,request.observacion());}
    @PutMapping("/alertas/dias") public CambioMasivoResultadoDto cambiarDias(@Valid @RequestBody CambioMasivoDiasRequest request){return service.cambiarDiasMasivos(request.diasAlertaPrevia());}
}
