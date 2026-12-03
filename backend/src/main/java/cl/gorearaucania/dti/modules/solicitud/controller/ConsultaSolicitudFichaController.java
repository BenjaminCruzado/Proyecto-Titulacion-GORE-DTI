package cl.gorearaucania.dti.modules.solicitud.controller;

import cl.gorearaucania.dti.modules.solicitud.dto.SolicitudFichaDetalleDto;
import cl.gorearaucania.dti.modules.solicitud.dto.SolicitudFichaPaginaDto;
import cl.gorearaucania.dti.modules.solicitud.dto.SolicitudEstadosResumenDto;
import cl.gorearaucania.dti.modules.solicitud.service.SolicitudFichaService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Read-only queries for received requests. */
@RestController
@RequestMapping("/api/solicitudes-ficha")
@Validated
public class ConsultaSolicitudFichaController {
    private final SolicitudFichaService service;

    public ConsultaSolicitudFichaController(SolicitudFichaService service) {
        this.service = service;
    }

    @GetMapping
    public SolicitudFichaPaginaDto listar(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String tipo,
            @RequestParam(defaultValue = "false") boolean incluirProcesadas,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return incluirProcesadas
                ? service.listar(q, tipo, true, page, size)
                : service.listar(q, tipo, page, size);
    }

    @GetMapping("/resumen-estados")
    public SolicitudEstadosResumenDto resumenEstados() {
        return service.resumenEstadosActivos();
    }

    @GetMapping("/{id}")
    public SolicitudFichaDetalleDto obtener(@PathVariable @Positive Integer id) {
        return service.obtener(id);
    }
}
