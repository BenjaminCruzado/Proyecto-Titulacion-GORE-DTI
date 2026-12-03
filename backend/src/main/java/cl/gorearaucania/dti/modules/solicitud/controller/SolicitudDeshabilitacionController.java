package cl.gorearaucania.dti.modules.solicitud.controller;

import cl.gorearaucania.dti.modules.solicitud.dto.SolicitudDeshabilitacionDtos.EjecucionRequest;
import cl.gorearaucania.dti.modules.solicitud.dto.SolicitudDeshabilitacionDtos.EjecucionResponse;
import cl.gorearaucania.dti.modules.solicitud.dto.SolicitudDeshabilitacionDtos.SolicitudDeshabilitacionPreviewDto;
import cl.gorearaucania.dti.modules.solicitud.dto.SolicitudDeshabilitacionDtos.ChecklistDto;
import cl.gorearaucania.dti.modules.solicitud.dto.SolicitudDeshabilitacionDtos.MarcarTareaRequest;
import cl.gorearaucania.dti.modules.solicitud.service.SolicitudDeshabilitacionService;
import jakarta.validation.constraints.Positive;
import org.springframework.validation.annotation.Validated;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PutMapping;

@RestController
@RequestMapping("/api/solicitudes-ficha/{id}/deshabilitacion")
@Validated
public class SolicitudDeshabilitacionController {
    private final SolicitudDeshabilitacionService service;
    public SolicitudDeshabilitacionController(SolicitudDeshabilitacionService service) { this.service=service; }

    @GetMapping("/vista-previa")
    public SolicitudDeshabilitacionPreviewDto vistaPrevia(@PathVariable @Positive Integer id) {
        return service.vistaPrevia(id);
    }

    @PostMapping("/checklist/sincronizar")
    public ChecklistDto checklist(@PathVariable @Positive Integer id) {
        return service.checklist(id);
    }

    @PutMapping("/checklist/tareas/{tareaId}")
    public ChecklistDto marcarTarea(@PathVariable @Positive Integer id, @PathVariable @Positive Long tareaId,
            @Valid @RequestBody MarcarTareaRequest request) {
        return service.marcarTarea(id, tareaId, request.version(), request.completada());
    }

    @PostMapping("/ejecutar")
    public EjecucionResponse ejecutar(@PathVariable @Positive Integer id,@RequestBody EjecucionRequest request) {
        return service.ejecutar(id,request);
    }
}
