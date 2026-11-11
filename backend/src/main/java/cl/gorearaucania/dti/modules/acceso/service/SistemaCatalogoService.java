package cl.gorearaucania.dti.modules.acceso.service;

import cl.gorearaucania.dti.modules.acceso.dto.SistemaCatalogoDto;
import cl.gorearaucania.dti.modules.acceso.repository.SistemaCatalogoRepository;
import java.util.LinkedHashSet;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class SistemaCatalogoService {
    private static final int MAX_CODIGOS = 100;
    private static final int MAX_LONGITUD_CODIGO = 20;

    private final SistemaCatalogoRepository repository;

    public SistemaCatalogoService(SistemaCatalogoRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<SistemaCatalogoDto> buscarPorCodigos(List<String> codigos) {
        if (codigos == null || codigos.isEmpty() || codigos.size() > MAX_CODIGOS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Debe indicar entre 1 y 100 códigos de catálogo");
        }
        LinkedHashSet<String> unicos = new LinkedHashSet<>();
        for (String codigo : codigos) {
            String normalizado = codigo == null ? "" : codigo.trim();
            if (normalizado.isEmpty() || normalizado.length() > MAX_LONGITUD_CODIGO) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cada código debe tener entre 1 y 20 caracteres");
            }
            unicos.add(normalizado);
        }
        return repository.buscarPorCodigos(List.copyOf(unicos));
    }

    @Transactional(readOnly = true)
    public List<SistemaCatalogoDto> listarMethasys() {
        return repository.listarMethasys();
    }
}
