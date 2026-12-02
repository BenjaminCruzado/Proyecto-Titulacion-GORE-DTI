package cl.gorearaucania.dti.modules.acceso.controller;

import cl.gorearaucania.dti.modules.acceso.dto.SistemaCatalogoDto;
import cl.gorearaucania.dti.modules.acceso.dto.AccesoDtos.SistemaDto;
import cl.gorearaucania.dti.modules.acceso.service.AccesoService;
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
    private final AccesoService accesoService;

    public SistemaCatalogoController(SistemaCatalogoService service, AccesoService accesoService) {
        this.service = service;
        this.accesoService = accesoService;
    }

    @GetMapping
    public List<SistemaCatalogoDto> buscarPorCodigos(@RequestParam List<String> codigos) {
        return service.buscarPorCodigos(codigos);
    }

    @GetMapping("/catalogo-completo")
    public List<SistemaCatalogoDto> catalogoCompleto() {
        return accesoService.obtenerCatalogoCompleto().grupos().stream().flatMap(grupo -> java.util.stream.Stream.concat(
                grupo.sistemas().stream().map(sistema -> aCatalogo(sistema, grupo.nombre(), null)),
                grupo.subgrupos().stream().flatMap(subgrupo -> subgrupo.sistemas().stream()
                        .map(sistema -> aCatalogo(sistema, grupo.nombre(), subgrupo.nombre()))))).toList();
    }

    private static SistemaCatalogoDto aCatalogo(SistemaDto sistema, String grupo, String subgrupo) {
        return new SistemaCatalogoDto(sistema.idSistema(), sistema.codigoCatalogo(), grupo, subgrupo,
                sistema.nombre(), sistema.descripcion(), sistema.estadoSistema(), sistema.esCarpetaCompartida());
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
