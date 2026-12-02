package cl.gorearaucania.dti.modules.acceso.controller;

import cl.gorearaucania.dti.modules.acceso.dto.GrupoCorreoCatalogoDto;
import cl.gorearaucania.dti.modules.acceso.service.GrupoCorreoCatalogoService;
import java.util.List;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/grupos-correo")
@Validated
public class GrupoCorreoCatalogoController {
    private final GrupoCorreoCatalogoService service;

    public GrupoCorreoCatalogoController(GrupoCorreoCatalogoService service) {
        this.service = service;
    }

    @GetMapping
    public List<GrupoCorreoCatalogoDto> buscarPorCorreos(@RequestParam List<String> correos) {
        return service.buscarPorCorreosExactos(correos);
    }

    @GetMapping("/catalogo-completo")
    public List<GrupoCorreoCatalogoDto> catalogoCompleto() {
        return service.listarCatalogoCompleto();
    }
}
