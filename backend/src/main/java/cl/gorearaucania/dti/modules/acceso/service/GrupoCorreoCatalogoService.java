package cl.gorearaucania.dti.modules.acceso.service;

import cl.gorearaucania.dti.modules.acceso.dto.GrupoCorreoCatalogoDto;
import cl.gorearaucania.dti.modules.acceso.repository.GrupoCorreoCatalogoRepository;
import java.util.LinkedHashSet;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class GrupoCorreoCatalogoService {
    private static final int MAX_CORREOS = 100;
    private static final int MAX_LONGITUD_CORREO = 255;

    private final GrupoCorreoCatalogoRepository repository;

    public GrupoCorreoCatalogoService(GrupoCorreoCatalogoRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<GrupoCorreoCatalogoDto> buscarPorCorreosExactos(List<String> correos) {
        if (correos == null || correos.isEmpty() || correos.size() > MAX_CORREOS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Debe indicar entre 1 y 100 correos");
        }
        LinkedHashSet<String> unicosExactos = new LinkedHashSet<>();
        for (String correo : correos) {
            if (correo == null || correo.isBlank() || correo.length() > MAX_LONGITUD_CORREO) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cada correo debe tener entre 1 y 255 caracteres");
            }
            // No se recorta ni cambia el correo: la búsqueda debe ser exacta.
            unicosExactos.add(correo);
        }
        return repository.buscarPorCorreosExactos(List.copyOf(unicosExactos));
    }

    @Transactional(readOnly = true)
    public List<GrupoCorreoCatalogoDto> listarCatalogoCompleto() {
        return repository.listarCatalogoCompleto();
    }
}
