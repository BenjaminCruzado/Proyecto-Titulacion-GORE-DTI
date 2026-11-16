package cl.gorearaucania.dti.modules.solicitud.controller;

import cl.gorearaucania.dti.modules.solicitud.dto.SolicitudPreparacionRequest;
import cl.gorearaucania.dti.modules.solicitud.dto.SolicitudPreparacionResponse;
import cl.gorearaucania.dti.modules.solicitud.dto.SolicitudUsuarioPreparacionRequest;
import cl.gorearaucania.dti.modules.solicitud.service.SolicitudPreparacionService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/solicitudes-ficha/{id}/progreso")
@Validated
public class SolicitudPreparacionController {
    private final SolicitudPreparacionService service;

    public SolicitudPreparacionController(SolicitudPreparacionService service) {
        this.service = service;
    }

    @GetMapping
    public SolicitudPreparacionResponse obtener(@PathVariable @Positive Integer id) {
        return service.obtener(id);
    }

    @PutMapping
    public SolicitudPreparacionResponse guardar(@PathVariable @Positive Integer id,
            @Valid @RequestBody SolicitudPreparacionRequest request) {
        return service.guardar(id, request.datosJsonPreparacion());
    }

    @PutMapping("/usuario")
    public SolicitudPreparacionResponse guardarUsuario(@PathVariable @Positive Integer id,
            @Valid @RequestBody SolicitudUsuarioPreparacionRequest request) {
        return service.guardarUsuario(id, request.revision(), request.usuario());
    }
}
