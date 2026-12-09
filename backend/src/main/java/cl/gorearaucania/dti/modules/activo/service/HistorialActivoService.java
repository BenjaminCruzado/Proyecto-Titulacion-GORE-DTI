package cl.gorearaucania.dti.modules.activo.service;

import cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.EventoHistorialActivoDto;
import cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.PaginaDto;
import cl.gorearaucania.dti.modules.activo.repository.HistorialActivoRepository;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.web.server.ResponseStatusException;

@Service
public class HistorialActivoService {
    private static final int MAX_PAGE_SIZE = 100;
    private final HistorialActivoRepository repository;

    public HistorialActivoService(HistorialActivoRepository repository) { this.repository = repository; }

    @Transactional(propagation = Propagation.MANDATORY)
    public void registrarMovimiento(Integer idActivo, Integer idOperador, Integer idBodega,
                                   String tipoMovimiento, String observacion) {
        repository.registrarMovimiento(idActivo, idOperador, idBodega, tipoMovimiento, observacion);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void registrarMovimiento(Integer idActivo, Integer idOperador, Integer idFuncionarioRelacionado,
                                    Integer idBodega, String tipoMovimiento, String observacion) {
        repository.registrarMovimiento(idActivo, idOperador, idFuncionarioRelacionado,
                idBodega, tipoMovimiento, observacion);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void registrarMovimiento(Integer idActivo, Integer idOperador, Integer idFuncionarioRelacionado,
                                    Integer idBodega, Integer idAsignacion, String tipoMovimiento, String observacion) {
        repository.registrarMovimiento(idActivo, idOperador, idFuncionarioRelacionado,
                idBodega, idAsignacion, tipoMovimiento, observacion);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void registrarCorreccion(Integer idActivo, Integer actorId, Integer funcionarioId,
                                    Integer idAsignacion, Integer idCorreccion, String observacion) {
        repository.registrarCorreccion(idActivo, actorId, funcionarioId, idAsignacion, idCorreccion, observacion);
    }

    @Transactional(readOnly = true)
    public PaginaDto<EventoHistorialActivoDto> historial(Integer idActivo, int page, int size) {
        return historial(idActivo, "todos", page, size);
    }

    @Transactional(readOnly = true)
    public PaginaDto<EventoHistorialActivoDto> historial(Integer idActivo, String clase, int page, int size) {
        if (idActivo == null || idActivo < 1) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "idActivo debe ser positivo");
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Paginación inválida");
        if (!repository.existeActivo(idActivo)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Activo no encontrado");
        if (!List.of("todos", "movimientos", "tecnicas", "funcionarios").contains(clase)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Clase de historial inválida");
        long total = repository.contar(idActivo, clase);
        List<EventoHistorialActivoDto> eventos = repository.listar(idActivo, clase, size, (long) page * size);
        int pages = (int) ((total + size - 1) / size);
        return new PaginaDto<>(eventos, page, size, total, pages);
    }
}
