package cl.gorearaucania.dti.modules.induccion.controller;

import cl.gorearaucania.dti.modules.induccion.dto.InduccionDtos.*;
import cl.gorearaucania.dti.modules.induccion.service.InduccionService;
import cl.gorearaucania.dti.security.FuncionarioPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/induccion")
@Validated
@PreAuthorize("hasAnyRole('PersonalDTI','JefeDTI','Practicante')")
public class InduccionController {
    private final InduccionService service;

    public InduccionController(InduccionService service) { this.service = service; }

    @GetMapping("/categorias")
    public List<CategoriaDto> categorias(@AuthenticationPrincipal FuncionarioPrincipal principal) {
        return service.categorias(!admin(principal));
    }

    @PostMapping("/categorias")
    @PreAuthorize("hasAnyRole('PersonalDTI','JefeDTI')")
    public CategoriaCreadaDto crearCategoria(@Valid @RequestBody CrearCategoriaRequest request) {
        return service.crearCategoria(request.nombreCategoria());
    }

    @PutMapping("/categorias/{id}")
    @PreAuthorize("hasAnyRole('PersonalDTI','JefeDTI')")
    public CategoriaDto renombrarCategoria(@PathVariable @Positive int id,
                                           @Valid @RequestBody RenombrarCategoriaRequest request) {
        return service.renombrarCategoria(id, request.nombreCategoria());
    }

    @GetMapping("/categorias/{id}/fichas-asociadas")
    @PreAuthorize("hasAnyRole('PersonalDTI','JefeDTI')")
    public CategoriaEliminacionPreviewDto vistaPreviaEliminacionCategoria(@PathVariable @Positive int id) {
        return service.vistaPreviaEliminacionCategoria(id);
    }

    @DeleteMapping("/categorias/{id}")
    @PreAuthorize("hasAnyRole('PersonalDTI','JefeDTI')")
    public CategoriaEliminadaDto eliminarCategoria(@PathVariable @Positive int id,
                                                    @RequestHeader(value = "If-Match", required = false) String revision) {
        return service.eliminarCategoria(id, revision);
    }

    @GetMapping("/fichas")
    public PaginaFichasDto listarFichas(
            @RequestParam(required = false) @Size(max = 200) String q,
            @RequestParam(required = false) @Positive Integer categoriaId,
            @RequestParam(defaultValue = "false") boolean sinCategoria,
            @RequestParam(required = false) String estado,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "24") @Min(1) @Max(100) int size,
            @AuthenticationPrincipal FuncionarioPrincipal principal) {
        return service.listarFichas(q, categoriaId, sinCategoria, estado, admin(principal), page, size);
    }

    @GetMapping("/fichas/{id}")
    public FichaDto obtenerFicha(@PathVariable @Positive int id,
                                 @AuthenticationPrincipal FuncionarioPrincipal principal) {
        return service.obtenerFicha(id, admin(principal));
    }

    @PostMapping("/fichas")
    @PreAuthorize("hasAnyRole('PersonalDTI','JefeDTI')")
    public FichaDto crearFicha(@Valid @RequestBody CrearFichaRequest request,
                               @AuthenticationPrincipal FuncionarioPrincipal principal) {
        return service.crearFicha(request, principal.idFuncionario());
    }

    @PutMapping("/fichas/{id}")
    @PreAuthorize("hasAnyRole('PersonalDTI','JefeDTI')")
    public FichaDto editarFicha(@PathVariable @Positive int id, @Valid @RequestBody EditarFichaRequest request) {
        return service.editarFicha(id, request);
    }

    @PatchMapping("/fichas/{id}/estado")
    @PreAuthorize("hasAnyRole('PersonalDTI','JefeDTI')")
    public FichaDto cambiarEstado(@PathVariable @Positive int id, @Valid @RequestBody CambiarEstadoRequest request) {
        return service.cambiarEstado(id, request.estadoFicha());
    }

    @DeleteMapping("/fichas/{id}")
    @PreAuthorize("hasAnyRole('PersonalDTI','JefeDTI')")
    public void eliminarFicha(@PathVariable @Positive int id) { service.eliminarFicha(id); }

    private boolean admin(FuncionarioPrincipal principal) {
        return principal != null && ("PersonalDTI".equals(principal.rol()) || "JefeDTI".equals(principal.rol()));
    }
}
