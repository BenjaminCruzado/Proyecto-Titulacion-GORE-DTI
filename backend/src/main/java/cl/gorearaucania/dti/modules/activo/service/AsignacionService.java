package cl.gorearaucania.dti.modules.activo.service;

import cl.gorearaucania.dti.modules.activo.dto.AsignacionDtos.*;
import cl.gorearaucania.dti.modules.activo.repository.AsignacionRepository;
import cl.gorearaucania.dti.modules.activo.repository.AsignacionRepository.AsignacionLock;
import cl.gorearaucania.dti.modules.activo.repository.AsignacionRepository.RegistroActivo;
import cl.gorearaucania.dti.security.ActorActual;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AsignacionService {
    private static final int MAX_PAGE_SIZE = 100;
    private final AsignacionRepository repository;
    private final HistorialActivoService historial;

    public AsignacionService(AsignacionRepository repository, HistorialActivoService historial) {
        this.repository = repository;
        this.historial = historial;
    }

    @Transactional
    public OperacionAsignacionDto asignar(Integer idFuncionario, CrearAsignacionRequest request) {
        if (idFuncionario == null || idFuncionario < 1) throw badRequest("idFuncionario debe ser positivo.");
        String estadoFuncionario = repository.bloquearEstadoFuncionario(idFuncionario);
        if (estadoFuncionario == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Funcionario no encontrado.");
        if (!"Activo".equals(estadoFuncionario)) throw conflicto("Solo los funcionarios con estado Activo pueden recibir asignaciones.");

        RegistroActivo activo = repository.bloquearActivo(request.idActivo());
        if (activo == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Activo no encontrado.");
        List<AsignacionLock> vigentes = repository.bloquearAsignaciones(request.idActivo());
        if (!"Disponible".equals(activo.estado()) || activo.idBodega() != null || !vigentes.isEmpty()) {
            throw conflicto("El activo ya no cumple las condiciones para asignación. Debe estar Disponible, sin bodega y sin custodia vigente.");
        }

        int actor = ActorActual.idFuncionario();
        Integer asignacion = repository.crearAsignacion(idFuncionario, request.idActivo(), actor);
        if (repository.actualizarActivo(request.idActivo(), "Asignado", null) != 1) {
            throw conflicto("No se pudo actualizar el estado del activo.");
        }
        historial.registrarMovimiento(request.idActivo(), actor, idFuncionario, null, asignacion, "Asignacion",
                "Asignación de activo al funcionario.");
        return new OperacionAsignacionDto(asignacion, request.idActivo(), idFuncionario, "Asignado", "Vigente", "Asignacion");
    }

    @Transactional
    public OperacionAsignacionDto devolverAStock(Integer idAsignacion, DevolucionRequest request) {
        return devolverAStock(idAsignacion,request,false);
    }

    @Transactional
    public OperacionAsignacionDto devolverPorDeshabilitacion(Integer idAsignacion,DevolucionRequest request) {
        return devolverAStock(idAsignacion,request,true);
    }

    private OperacionAsignacionDto devolverAStock(Integer idAsignacion,DevolucionRequest request,boolean incluirEnCorreccion) {
        if (!"STOCK".equals(request.destino())) throw badRequest("Este endpoint solo admite destino STOCK. Para Bodega DTI utilice el ingreso de Bodega.");
        AsignacionLock referencia = repository.buscarAsignacion(idAsignacion);
        if (referencia == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Asignación no encontrada.");
        // Las deshabilitaciones y las modificaciones de custodia toman primero el bloqueo del funcionario.
        // Mantener este orden evita que una devolución compita con la deshabilitación por activo/asignación.
        if (repository.bloquearEstadoFuncionario(referencia.idFuncionario()) == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Funcionario de la asignación no encontrado.");
        }
        Integer idActivo = repository.activoIdDeAsignacion(idAsignacion);
        if (idActivo == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Activo de la asignación no encontrado.");
        RegistroActivo estado = repository.bloquearActivo(idActivo);
        if (estado == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Activo de la asignación no encontrado.");
        List<AsignacionLock> vigentes = incluirEnCorreccion
                ? repository.bloquearAsignaciones(idActivo,true) : repository.bloquearAsignaciones(idActivo);
        if (!"Asignado".equals(estado.estado()) || estado.idBodega() != null || vigentes.size() != 1
                || !vigentes.getFirst().id().equals(idAsignacion)
                || !vigentes.getFirst().idFuncionario().equals(referencia.idFuncionario())) {
            throw conflicto("La asignación y el estado del activo son inconsistentes; no se modificó ningún dato.");
        }
        if (repository.tieneCorreccionPendiente(idAsignacion)) {
            throw conflicto("La asignación tiene una solicitud de corrección pendiente; no se puede devolver al stock.");
        }

        int actor = ActorActual.idFuncionario();
        int cerradas=incluirEnCorreccion?repository.cerrarAsignacion(idAsignacion,true):repository.cerrarAsignacion(idAsignacion);
        if (cerradas != 1) throw conflicto("La asignación ya no está vigente.");
        if (repository.actualizarActivo(idActivo, "Disponible", null) != 1) throw conflicto("No se pudo devolver el activo al stock.");
        String nota = "Devolución a stock operativo\nMotivo: " + limpiar(request.motivo())
                + "\nDestino: Stock operativo\nObservación: " + limpiar(request.observacion());
        historial.registrarMovimiento(idActivo, actor, referencia.idFuncionario(), null, idAsignacion, "Devolucion", nota);
        return new OperacionAsignacionDto(idAsignacion, idActivo, referencia.idFuncionario(), "Disponible", "Devuelto", "Devolucion");
    }

    @Transactional(readOnly = true)
    public PaginaAsignacionesDto listarVigentes(String q, int page, int size) {
        return listarVigentes(q, page, size, false);
    }

    @Transactional(readOnly = true)
    public PaginaAsignacionesDto listarVigentes(String q, int page, int size, boolean soloComputadores) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) throw badRequest("Paginación inválida.");
        if (q != null && q.length() > 100) throw badRequest("q no puede superar 100 caracteres.");
        long total = repository.contarVigentes(q, soloComputadores);
        List<AsignacionVigenteDto> contenido = repository.listarVigentes(q, soloComputadores, size, (long) page * size);
        return new PaginaAsignacionesDto(contenido, page, size, total, (int) ((total + size - 1) / size));
    }

    private static String limpiar(String value) { return value == null || value.isBlank() ? "—" : value.trim(); }
    private static ResponseStatusException conflicto(String message) { return new ResponseStatusException(HttpStatus.CONFLICT, message); }
    private static ResponseStatusException badRequest(String message) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, message); }
}
