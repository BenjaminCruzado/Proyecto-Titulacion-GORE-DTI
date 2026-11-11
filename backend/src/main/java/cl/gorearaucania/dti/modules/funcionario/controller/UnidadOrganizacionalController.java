package cl.gorearaucania.dti.modules.funcionario.controller;

import cl.gorearaucania.dti.modules.funcionario.dto.UnidadOrganizacionalDto;
import cl.gorearaucania.dti.modules.funcionario.service.UnidadCategoria;
import cl.gorearaucania.dti.modules.funcionario.service.UnidadOrganizacionalService;
import jakarta.validation.constraints.Positive;
import java.util.List;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/unidades-organizacionales")
@Validated
public class UnidadOrganizacionalController {
    private final UnidadOrganizacionalService service;

    public UnidadOrganizacionalController(UnidadOrganizacionalService service) {
        this.service = service;
    }

    @GetMapping
    public List<UnidadOrganizacionalDto> listar(@RequestParam(required = false) UnidadCategoria categoria) {
        return service.listar(categoria);
    }

    @GetMapping("/{id}/hijas")
    public List<UnidadOrganizacionalDto> listarHijas(
            @PathVariable @Positive Integer id,
            @RequestParam(required = false) String tipoNivel) {
        return service.listarHijas(id, tipoNivel);
    }
}
