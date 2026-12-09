package cl.gorearaucania.dti.modules.activo.controller;

import cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.ActivoDetalleDto;
import cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.ActivoResumenDto;
import cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.BajaActivoRequest;
import cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.CandidatoIngresoDto;
import cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.CatalogosBodegaDto;
import cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.MetricasBodegaDto;
import cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.OperacionBodegaDto;
import cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.ObservacionRequest;
import cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.SalidaStockRequest;
import cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.PaginaDto;
import cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.TrasladoBodegaRequest;
import cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.IngresoBodegaRequest;
import cl.gorearaucania.dti.modules.activo.service.BodegaService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/bodega")
@Validated
public class BodegaController {
    private final BodegaService service;
    public BodegaController(BodegaService service) { this.service = service; }

    @GetMapping("/activos")
    public PaginaDto<ActivoResumenDto> activos(
            @RequestParam(required = false) @Positive Integer ubicacionId,
            @RequestParam(required = false) String categoria,
            @RequestParam(required = false) String tipoEquipo,
            @RequestParam(required = false) String estado,
            @RequestParam(defaultValue = "") String q,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.listar(ubicacionId, categoria, tipoEquipo, estado, q, page, size);
    }

    @GetMapping("/activos/candidatos-ingreso")
    public java.util.List<CandidatoIngresoDto> candidatosIngreso(@RequestParam(defaultValue = "") String q) {
        return service.candidatosIngreso(q);
    }

    @GetMapping("/activos/{id}")
    public ActivoDetalleDto detalle(@PathVariable @Positive Integer id) { return service.detalle(id); }

    @GetMapping("/catalogos")
    public CatalogosBodegaDto catalogos() { return service.catalogos(); }

    @GetMapping("/metricas")
    public MetricasBodegaDto metricas(@RequestParam(required = false) String categoria) { return service.metricas(categoria); }

    @PostMapping("/ingresos")
    public OperacionBodegaDto ingresar(@Valid @RequestBody IngresoBodegaRequest request) { return service.ingresar(request); }

    @PostMapping("/activos/{id}/traslados")
    public OperacionBodegaDto trasladar(@PathVariable @Positive Integer id,
                                        @Valid @RequestBody TrasladoBodegaRequest request) { return service.trasladar(id, request); }

    @PostMapping("/activos/{id}/reparacion")
    public OperacionBodegaDto iniciarReparacion(@PathVariable @Positive Integer id,
                                                @Valid @RequestBody ObservacionRequest request) { return service.iniciarReparacion(id, request); }

    @PostMapping("/activos/{id}/reparacion/cierre")
    public OperacionBodegaDto finalizarReparacion(@PathVariable @Positive Integer id,
                                                 @Valid @RequestBody ObservacionRequest request) { return service.finalizarReparacion(id, request); }

    @PostMapping("/activos/{id}/salida-stock")
    public OperacionBodegaDto salidaStock(@PathVariable @Positive Integer id,
                                          @Valid @RequestBody SalidaStockRequest request) { return service.salidaStock(id, request); }

    @PostMapping("/activos/{id}/baja")
    public OperacionBodegaDto darDeBaja(@PathVariable @Positive Integer id,
                                        @Valid @RequestBody BajaActivoRequest request) { return service.darDeBaja(id, request); }
}
