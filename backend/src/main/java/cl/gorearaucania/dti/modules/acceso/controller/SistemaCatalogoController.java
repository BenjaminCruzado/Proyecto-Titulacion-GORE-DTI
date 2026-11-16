package cl.gorearaucania.dti.modules.acceso.controller;

import cl.gorearaucania.dti.modules.acceso.dto.SistemaCatalogoDto;
import cl.gorearaucania.dti.modules.acceso.service.SistemaCatalogoService;
import cl.gorearaucania.dti.modules.acceso.service.PlataformaPerfilCatalogo;
import java.util.List;
import java.util.Map;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/sistemas-institucionales")
@Validated
public class SistemaCatalogoController {
    private final SistemaCatalogoService service;

    public SistemaCatalogoController(SistemaCatalogoService service) {
        this.service = service;
    }

    @GetMapping
    public List<SistemaCatalogoDto> buscarPorCodigos(@RequestParam List<String> codigos) {
        return service.buscarPorCodigos(codigos);
    }

    @GetMapping("/methasys")
    public List<SistemaCatalogoDto> listarMethasys() {
        return service.listarMethasys();
    }

    @GetMapping("/perfiles-plataformas")
    public Map<String, List<String>> perfilesPlataformas() {
        return PlataformaPerfilCatalogo.todos();
    }
}
