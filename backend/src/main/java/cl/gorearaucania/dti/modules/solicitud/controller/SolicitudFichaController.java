package cl.gorearaucania.dti.modules.solicitud.controller;

import cl.gorearaucania.dti.modules.solicitud.dto.RecepcionSolicitudFichaRequest;
import cl.gorearaucania.dti.modules.solicitud.dto.RecepcionSolicitudFichaResponse;
import cl.gorearaucania.dti.modules.solicitud.service.SolicitudFichaService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/solicitudes-ficha")
@Validated
public class SolicitudFichaController {
    private final SolicitudFichaService service;

    public SolicitudFichaController(SolicitudFichaService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<RecepcionSolicitudFichaResponse> recibir(
            @Valid @RequestBody RecepcionSolicitudFichaRequest request) {
        var resultado = service.recibir(request);
        return ResponseEntity.status(resultado.creada() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(resultado.solicitud());
    }
}
