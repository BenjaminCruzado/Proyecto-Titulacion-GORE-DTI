package cl.gorearaucania.dti.modules.licencia.controller;

import cl.gorearaucania.dti.modules.licencia.dto.LicenciaDtos.ProveedorDto;
import cl.gorearaucania.dti.modules.licencia.service.LicenciaService;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/proveedores")
@Validated
public class ProveedorController {
    private final LicenciaService service;
    public ProveedorController(LicenciaService service){this.service=service;}
    @GetMapping public List<ProveedorDto> buscar(@RequestParam(defaultValue="") @Size(max=120) String q){return service.proveedores(q);}
}
