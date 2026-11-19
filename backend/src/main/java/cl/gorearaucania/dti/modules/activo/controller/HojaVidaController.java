package cl.gorearaucania.dti.modules.activo.controller;

import cl.gorearaucania.dti.modules.activo.dto.CorreccionDtos.HojaVidaDto;
import cl.gorearaucania.dti.modules.activo.service.CorreccionService;
import jakarta.validation.constraints.Positive;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/activos")
@Validated
public class HojaVidaController {
    private final CorreccionService service;
    public HojaVidaController(CorreccionService service) { this.service=service; }
    @GetMapping("/{id}/hoja-vida")
    public HojaVidaDto hojaVida(@PathVariable @Positive Integer id) { return service.hojaVida(id); }
}
