package cl.gorearaucania.dti.modules.acceso.controller;

import java.util.List;

import cl.gorearaucania.dti.modules.acceso.dto.AccesoDtos.ActualizacionAccesosDto;
import cl.gorearaucania.dti.modules.acceso.dto.AccesoDtos.AccesosFuncionarioDto;
import cl.gorearaucania.dti.modules.acceso.dto.AccesoDtos.ActualizarAccesosRequest;
import cl.gorearaucania.dti.modules.acceso.dto.AccesoDtos.EventoHistorialAccesoDto;
import cl.gorearaucania.dti.modules.acceso.dto.AccesoDtos.MethasysPerfilAsignadoDto;
import cl.gorearaucania.dti.modules.acceso.service.AccesoService;
import cl.gorearaucania.dti.modules.funcionario.dto.PaginaDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/funcionarios/{id}/accesos")
@Validated
public class AccesoController {
    private final AccesoService service;

    public AccesoController(AccesoService service) {
        this.service = service;
    }

    @GetMapping
    public AccesosFuncionarioDto obtener(
            @PathVariable @Positive Integer id,
            @RequestParam(defaultValue = "consulta") String modo) {
        if (!modo.equals("consulta") && !modo.equals("edicion")) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.BAD_REQUEST, "modo debe ser consulta o edicion");
        }
        return service.obtenerAccesos(id, modo.equals("edicion"));
    }

    @GetMapping("/methasys")
    public List<MethasysPerfilAsignadoDto> methasysHabilitados(@PathVariable @Positive Integer id) {
        return service.listarMethasysHabilitados(id);
    }

    @PatchMapping
    public ActualizacionAccesosDto actualizar(
            @PathVariable @Positive Integer id,
            @Valid @RequestBody ActualizarAccesosRequest request) {
        return service.actualizar(id, request);
    }

    @GetMapping("/historial")
    public PaginaDto<EventoHistorialAccesoDto> historial(
            @PathVariable @Positive Integer id,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.historial(id, page, size);
    }
}
