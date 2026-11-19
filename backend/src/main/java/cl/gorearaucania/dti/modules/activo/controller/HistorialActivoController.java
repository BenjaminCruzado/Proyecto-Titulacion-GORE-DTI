package cl.gorearaucania.dti.modules.activo.controller;

import cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.EventoHistorialActivoDto;
import cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.PaginaDto;
import cl.gorearaucania.dti.modules.activo.service.HistorialActivoService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/activos")
@Validated
public class HistorialActivoController {
    private final HistorialActivoService service;

    public HistorialActivoController(HistorialActivoService service) { this.service = service; }

    @GetMapping("/{id}/historial")
    public PaginaDto<EventoHistorialActivoDto> historial(
            @PathVariable @Positive Integer id,
            @RequestParam(defaultValue = "todos") String clase,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.historial(id, clase, page, size);
    }

    public PaginaDto<EventoHistorialActivoDto> historial(Integer id, int page, int size) {
        return service.historial(id, page, size);
    }
}
