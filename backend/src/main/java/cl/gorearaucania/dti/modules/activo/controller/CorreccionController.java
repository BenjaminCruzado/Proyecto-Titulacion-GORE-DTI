package cl.gorearaucania.dti.modules.activo.controller;

import cl.gorearaucania.dti.modules.activo.dto.CorreccionDtos.*;
import cl.gorearaucania.dti.modules.activo.service.CorreccionService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/correcciones-asignacion")
@Validated
public class CorreccionController {
    private final CorreccionService service;
    public CorreccionController(CorreccionService service) { this.service=service; }
    @GetMapping("/pendientes") public PaginaSolicitudesDto pendientes(
            @RequestParam(defaultValue="0") @Min(0) int page,
            @RequestParam(defaultValue="20") @Min(1) @Max(100) int size) { return service.pendientes(page,size); }
    @GetMapping("/historial") public PaginaSolicitudesDto historial(
            @RequestParam(defaultValue="0") @Min(0) int page,
            @RequestParam(defaultValue="20") @Min(1) @Max(100) int size) { return service.historial(page,size); }
    @PostMapping public SolicitudDto solicitar(@Valid @RequestBody SolicitudRequest request) { return service.solicitar(request); }
    @PostMapping("/{id}/resolver") public ResolucionDto resolver(@PathVariable @Positive Integer id,
            @Valid @RequestBody ResolucionRequest request) { return service.resolver(id,request); }
}
