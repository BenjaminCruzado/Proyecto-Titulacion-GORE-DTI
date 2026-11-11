package cl.gorearaucania.dti.modules.solicitud.controller;

import cl.gorearaucania.dti.modules.solicitud.dto.SolicitudAprobacionResponse;
import cl.gorearaucania.dti.modules.solicitud.service.SolicitudAprobacionService;
import jakarta.validation.constraints.Positive;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/solicitudes-ficha")
@Validated
public class SolicitudAprobacionController {
    private final SolicitudAprobacionService service;
    public SolicitudAprobacionController(SolicitudAprobacionService service) { this.service = service; }

    @PostMapping("/{id}/aprobar")
    public SolicitudAprobacionResponse aprobar(@PathVariable @Positive Integer id) {
        return service.aprobar(id);
    }
}
