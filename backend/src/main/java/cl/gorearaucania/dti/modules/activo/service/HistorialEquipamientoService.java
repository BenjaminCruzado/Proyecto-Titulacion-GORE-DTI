package cl.gorearaucania.dti.modules.activo.service;

import cl.gorearaucania.dti.modules.activo.dto.HistorialEquipamientoDto;
import cl.gorearaucania.dti.modules.activo.dto.HistorialEquipamientoDto.ActivoHistoricoDto;
import cl.gorearaucania.dti.modules.activo.dto.HistorialEquipamientoDto.ResponsableMovimientoDto;
import cl.gorearaucania.dti.modules.activo.repository.HistorialEquipamientoRepository;
import cl.gorearaucania.dti.modules.activo.repository.HistorialEquipamientoRepository.EventoRow;
import cl.gorearaucania.dti.modules.funcionario.dto.PaginaDto;
import cl.gorearaucania.dti.modules.funcionario.repository.FuncionarioRepository;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class HistorialEquipamientoService {
    private static final int MAX_PAGE_SIZE = 100;
    private final FuncionarioRepository funcionarioRepository;
    private final HistorialEquipamientoRepository historialRepository;

    public HistorialEquipamientoService(
            FuncionarioRepository funcionarioRepository,
            HistorialEquipamientoRepository historialRepository) {
        this.funcionarioRepository = funcionarioRepository;
        this.historialRepository = historialRepository;
    }

    @Transactional(readOnly = true)
    public PaginaDto<HistorialEquipamientoDto> historial(Integer funcionarioId, int page, int size) {
        if (funcionarioId == null || funcionarioId < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "idFuncionario debe ser positivo");
        }
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Paginación inválida");
        }
        if (!funcionarioRepository.existsById(funcionarioId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Funcionario no encontrado");
        }

        long total = historialRepository.contarEventos(funcionarioId);
        long offset = (long) page * size;
        List<HistorialEquipamientoDto> eventos = historialRepository
                .listarEventos(funcionarioId, size, offset).stream().map(HistorialEquipamientoService::aDto).toList();
        int paginas = (int) ((total + size - 1) / size);
        return new PaginaDto<>(eventos, page, size, total, paginas);
    }

    private static HistorialEquipamientoDto aDto(EventoRow row) {
        String tipo = switch (row.tipoMovimiento()) {
            case "Asignacion" -> "Asignación";
            case "Devolucion" -> "Devolución";
            case "Ingreso_Bodega" -> "Devolución a Bodega";
            default -> row.tipoMovimiento();
        };
        String nombre = row.responsableNombre();
        if (nombre == null || nombre.isBlank()) nombre = "Responsable no disponible";
        return new HistorialEquipamientoDto(
                row.idHistorialActivo(), row.fechaMovimiento(), tipo,
                new ActivoHistoricoDto(row.idActivo(), row.categoriaEquipo(), row.tipoEquipo(), row.marca(),
                        row.modelo(), row.numeroSerie(), row.codigoInventario()),
                new ResponsableMovimientoDto(row.responsableId(), nombre, row.responsableRut()),
                row.observacion());
    }
}
