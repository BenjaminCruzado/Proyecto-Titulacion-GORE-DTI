package cl.gorearaucania.dti.modules.funcionario.controller;

import cl.gorearaucania.dti.modules.funcionario.dto.FuncionarioDetalleDto;
import cl.gorearaucania.dti.modules.funcionario.dto.FuncionarioResumenDto;
import cl.gorearaucania.dti.modules.funcionario.dto.PaginaDto;
import cl.gorearaucania.dti.modules.funcionario.dto.ValidacionIdentificadoresFuncionarioDto;
import cl.gorearaucania.dti.modules.funcionario.service.FuncionarioService;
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
@RequestMapping("/api/funcionarios")
@Validated
public class FuncionarioController {
    private final FuncionarioService service;

    public FuncionarioController(FuncionarioService service) {
        this.service = service;
    }

    @GetMapping
    public PaginaDto<FuncionarioResumenDto> buscar(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) @Positive Integer unidadId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String estadoGrupo) {
        if (estadoGrupo != null) return service.buscar(q, unidadId, page, size, sort, estadoGrupo);
        return service.buscar(q, unidadId, page, size, sort);
    }

    @GetMapping("/busqueda-jefatura")
    public PaginaDto<FuncionarioResumenDto> buscarCoincidenciasJefatura(
            @RequestParam String q,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "10") @Min(1) @Max(100) int size) {
        return service.buscarCoincidenciasJefatura(q, page, size);
    }

    @GetMapping("/validar-identificadores")
    public ValidacionIdentificadoresFuncionarioDto validarIdentificadores(
            @RequestParam(required = false) String rut,
            @RequestParam(required = false) String correoInstitucional) {
        return service.validarIdentificadores(rut, correoInstitucional);
    }

    @GetMapping("/{id}")
    public FuncionarioDetalleDto obtener(@PathVariable @Positive Integer id) {
        return service.obtener(id);
    }
}
