package cl.gorearaucania.dti.modules.activo.controller;

import cl.gorearaucania.dti.modules.activo.dto.EquipamientoFuncionarioDto;
import cl.gorearaucania.dti.modules.activo.service.HistorialEquipamientoService;
import cl.gorearaucania.dti.modules.activo.service.EquipamientoFuncionarioService;
import cl.gorearaucania.dti.modules.funcionario.dto.PaginaDto;
import cl.gorearaucania.dti.modules.activo.dto.HistorialEquipamientoDto;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/funcionarios")
@Validated
public class EquipamientoFuncionarioController {
    private final EquipamientoFuncionarioService service;
    private final HistorialEquipamientoService historialService;

    public EquipamientoFuncionarioController(
            EquipamientoFuncionarioService service, HistorialEquipamientoService historialService) {
        this.service = service;
        this.historialService = historialService;
    }

    @GetMapping("/{id}/equipamiento")
    public EquipamientoFuncionarioDto obtener(@PathVariable @Positive Integer id) {
        return service.obtener(id);
    }

    @GetMapping("/{id}/equipamiento/historial")
    public PaginaDto<HistorialEquipamientoDto> historial(
            @PathVariable @Positive Integer id,
            @org.springframework.web.bind.annotation.RequestParam(defaultValue = "0") @Min(0) int page,
            @org.springframework.web.bind.annotation.RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return historialService.historial(id, page, size);
    }
}
