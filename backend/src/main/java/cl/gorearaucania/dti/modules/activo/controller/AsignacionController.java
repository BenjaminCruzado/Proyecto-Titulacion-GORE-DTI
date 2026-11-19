package cl.gorearaucania.dti.modules.activo.controller;

import cl.gorearaucania.dti.modules.activo.dto.AsignacionDtos.CrearAsignacionRequest;
import cl.gorearaucania.dti.modules.activo.dto.AsignacionDtos.DevolucionRequest;
import cl.gorearaucania.dti.modules.activo.dto.AsignacionDtos.OperacionAsignacionDto;
import cl.gorearaucania.dti.modules.activo.dto.AsignacionDtos.PaginaAsignacionesDto;
import cl.gorearaucania.dti.modules.activo.service.AsignacionService;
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
@RequestMapping("/api")
@Validated
public class AsignacionController {
    private final AsignacionService service;

    public AsignacionController(AsignacionService service) { this.service = service; }

    @GetMapping("/asignaciones/vigentes")
    public PaginaAsignacionesDto vigentes(@RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(defaultValue = "false") boolean soloComputadores) {
        return service.listarVigentes(q, page, size, soloComputadores);
    }

    @PostMapping("/funcionarios/{idFuncionario}/equipamiento/asignaciones")
    public OperacionAsignacionDto asignar(@PathVariable @Positive Integer idFuncionario,
            @Valid @RequestBody CrearAsignacionRequest request) {
        return service.asignar(idFuncionario, request);
    }

    @PostMapping("/asignaciones/{idAsignacion}/devolucion")
    public OperacionAsignacionDto devolver(@PathVariable @Positive Integer idAsignacion,
            @Valid @RequestBody DevolucionRequest request) {
        return service.devolverAStock(idAsignacion, request);
    }
}
