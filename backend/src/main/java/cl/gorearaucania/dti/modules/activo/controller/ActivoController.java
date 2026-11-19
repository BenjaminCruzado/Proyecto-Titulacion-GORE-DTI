package cl.gorearaucania.dti.modules.activo.controller;

import cl.gorearaucania.dti.modules.activo.dto.ActivoDtos.*;
import cl.gorearaucania.dti.modules.activo.service.ActivoService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/activos")
@Validated
public class ActivoController {
    private final ActivoService service;
    public ActivoController(ActivoService service){this.service=service;}

    @GetMapping("/catalogos") public CatalogosDto catalogos(){return service.catalogos();}
    @PostMapping("/tipos-equipo") public TipoEquipoDto crearTipo(@Valid @RequestBody TipoEquipoRequest request){return service.crearTipo(request);}
    @PostMapping("/procesadores") public ProcesadorDto crearProcesador(@Valid @RequestBody ProcesadorRequest request){return service.crearProcesador(request);}
    @GetMapping("/stock") public PaginaActivosDto stock(@RequestParam(defaultValue="") String q,
            @RequestParam(required=false) @Positive Integer tipoId,@RequestParam(required=false) String categoria,
            @RequestParam(defaultValue="0") @Min(0) int page,@RequestParam(defaultValue="20") @Min(1) @Max(100) int size){
        return service.stock(q,tipoId,categoria,page,size);
    }
    @GetMapping("/dashboard") public DashboardDto dashboard(){return service.dashboard();}
    @GetMapping("/validar-serie") public SerieDisponibleDto validarSerie(
            @RequestParam @NotBlank @Size(max=50) String marca,
            @RequestParam @NotBlank @Size(max=100) String numeroSerie,
            @RequestParam(required=false) @Positive Integer excluirActivoId){
        return new SerieDisponibleDto(service.serieDisponible(marca,numeroSerie,excluirActivoId));
    }
    @GetMapping("/{id}") public ActivoDto obtener(@PathVariable @Positive int id){return service.obtener(id);}
    @PostMapping public ActivoDto crear(@Valid @RequestBody ActivoRequest request){return service.crear(request);}
    @PutMapping("/{id}") public ActivoDto editar(@PathVariable @Positive int id,@Valid @RequestBody ActivoRequest request){return service.editar(id,request);}
    @PatchMapping("/{id}/clasificacion") public ActivoDto corregirClasificacion(@PathVariable @Positive int id,@Valid @RequestBody ClasificacionRequest request){return service.corregirClasificacion(id,request);}
}
