package cl.gorearaucania.dti.modules.funcionario.service;

import cl.gorearaucania.dti.modules.funcionario.dto.UnidadOrganizacionalDto;
import cl.gorearaucania.dti.modules.funcionario.repository.UnidadOrganizacionalProjection;
import cl.gorearaucania.dti.modules.funcionario.repository.UnidadOrganizacionalRepository;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class UnidadOrganizacionalService {
    private static final String NIVEL_DIVISION = "División";
    private static final String NIVEL_DEPARTAMENTO = "Departamento";
    private static final String NIVEL_CONTROL = "Unidad de Control";

    private final UnidadOrganizacionalRepository repository;

    public UnidadOrganizacionalService(UnidadOrganizacionalRepository repository) {
        this.repository = repository;
    }

    public List<UnidadOrganizacionalDto> listar(UnidadCategoria categoria) {
        List<UnidadOrganizacionalProjection> unidades;
        if (categoria == null) {
            unidades = repository.findAllProjections();
        } else {
            unidades = switch (categoria) {
                case DIVISIONES -> repository.findAllByTipoNivel(NIVEL_DIVISION);
                case DEPARTAMENTOS -> repository.findAllByTipoNivel(NIVEL_DEPARTAMENTO);
                case UNIDAD_CONTROL -> repository.findAllByTipoNivel(NIVEL_CONTROL);
                case OTRAS -> repository.findAllOtras();
            };
        }
        return unidades.stream().map(UnidadOrganizacionalService::aDto).toList();
    }

    public List<UnidadOrganizacionalDto> listarHijas(Integer idPadre, String tipoNivel) {
        if (!repository.existsById(idPadre)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Unidad organizacional no encontrada");
        }
        String nivel = tipoNivel == null ? null : tipoNivel.trim();
        List<UnidadOrganizacionalProjection> hijas = nivel == null || nivel.isEmpty()
                ? repository.findHijas(idPadre)
                : repository.findHijasByTipoNivel(idPadre, nivel);
        return hijas.stream().map(UnidadOrganizacionalService::aDto).toList();
    }

    private static UnidadOrganizacionalDto aDto(UnidadOrganizacionalProjection unidad) {
        return new UnidadOrganizacionalDto(unidad.getIdUnidad(), unidad.getNombre(), unidad.getTipoNivel(),
                unidad.getSigla(), unidad.getIdUnidadPadre());
    }
}
