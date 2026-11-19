package cl.gorearaucania.dti.modules.activo.service;

import cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.ActivoDetalleDto;
import cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.ActivoResumenDto;
import cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.BajaActivoRequest;
import cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.BajaResolucionDto;
import cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.CandidatoIngresoDto;
import cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.CatalogosBodegaDto;
import cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.DetalleComputadorDto;
import cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.InterfazRedDto;
import cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.MetricasBodegaDto;
import cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.OperacionBodegaDto;
import cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.ObservacionRequest;
import cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.PaginaDto;
import cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.TrasladoBodegaRequest;
import cl.gorearaucania.dti.modules.activo.repository.BodegaRepository;
import cl.gorearaucania.dti.modules.activo.repository.BodegaRepository.ActivoLock;
import cl.gorearaucania.dti.modules.activo.repository.BodegaRepository.ActivoRow;
import cl.gorearaucania.dti.modules.activo.service.HistorialActivoService;
import cl.gorearaucania.dti.security.ActorActual;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import static cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.IngresoBodegaRequest;

@Service
public class BodegaService {
    private static final int MAX_PAGE_SIZE = 100;
    private final BodegaRepository repository;
    private final HistorialActivoService historialService;

    public BodegaService(BodegaRepository repository, HistorialActivoService historialService) {
        this.repository = repository; this.historialService = historialService;
    }

    @Transactional(readOnly = true)
    public PaginaDto<ActivoResumenDto> listar(Integer ubicacionId, String categoria, String estado,
                                               String q, int page, int size) {
        validarPaginacion(page, size);
        int location = ubicacionId == null ? 0 : ubicacionId;
        if (location < 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "idBodega inválido");
        long total = repository.contar(location, categoria, estado, q);
        List<ActivoResumenDto> items = repository.listar(location, categoria, estado, q, size, (long) page * size)
                .stream().map(BodegaService::resumen).toList();
        return new PaginaDto<>(items, page, size, total, (int) ((total + size - 1) / size));
    }

    @Transactional(readOnly = true)
    public ActivoDetalleDto detalle(Integer id) {
        ActivoRow row = exigirActivo(id);
        return detalleDto(row, repository.listarInterfaces(id));
    }

    @Transactional(readOnly = true)
    public List<CandidatoIngresoDto> candidatosIngreso(String q) {
        return repository.candidatosIngreso(q, 30).stream().map(row -> new CandidatoIngresoDto(
                row.idActivo(), row.identificadorVisual(), row.tipoEquipo(), row.marca(), row.modelo(),
                row.numeroSerie(), row.estadoOperativo(), row.asignado(), row.funcionarioActual(),
                row.asignacionConsistente())).toList();
    }

    @Transactional(readOnly = true)
    public CatalogosBodegaDto catalogos() {
        return new CatalogosBodegaDto(repository.listarUbicaciones(), repository.listarCategorias());
    }

    @Transactional(readOnly = true)
    public MetricasBodegaDto metricas() {
        return new MetricasBodegaDto(repository.conteoUbicacion(), repository.conteoCategoria(),
                repository.conteoMarca(), repository.contarEnReparacion(), repository.contarStockOperativo());
    }

    @Transactional
    public OperacionBodegaDto ingresar(IngresoBodegaRequest request) {
        if (!repository.existeBodega(request.idBodega())) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Bodega no encontrada");
        ActivoLock activo = bloquear(request.idActivo());
        List<BodegaRepository.AsignacionVigente> asignaciones = repository.bloquearAsignacionesVigentes(request.idActivo());
        boolean desdeStock = "Disponible".equals(activo.estado()) && activo.idBodega() == null && asignaciones.isEmpty();
        boolean desdeAsignacion = "Asignado".equals(activo.estado()) && activo.idBodega() == null
                && asignaciones.size() == 1;
        if (!desdeStock && !desdeAsignacion) {
            throw conflicto("El activo no cumple las condiciones de stock disponible o asignación vigente para ingresar a bodega.");
        }
        BodegaRepository.AsignacionVigente asignacion = desdeAsignacion ? asignaciones.getFirst() : null;
        if (desdeAsignacion && repository.marcarAsignacionDevuelta(asignacion.idAsignacion()) != 1) {
            throw conflicto("La asignación vigente cambió y no se pudo cerrar la custodia. Recarga el activo e intenta nuevamente.");
        }
        repository.actualizarEstadoUbicacion(request.idActivo(), "En Bodega", request.idBodega());
        String nota = (desdeAsignacion
                ? "Devolución a Bodega desde asignación vigente\nFuncionario: " + asignacion.funcionario() + "\n"
                : "Ingreso a Bodega desde stock operativo\n")
                + "Motivo: " + limpiar(request.motivo()) + "\nObservación: " + limpiar(request.observacion());
        historialService.registrarMovimiento(request.idActivo(), ActorActual.idFuncionario(),
                desdeAsignacion ? asignacion.idFuncionario() : null, request.idBodega(),
                desdeAsignacion ? asignacion.idAsignacion() : null, "Ingreso_Bodega", nota);
        return operacion(request.idActivo());
    }

    @Transactional
    public OperacionBodegaDto trasladar(Integer id, TrasladoBodegaRequest request) {
        ActivoLock activo = bloquear(id);
        if (activo.idBodega() == null) throw conflicto("El activo no está almacenado en una bodega.");
        if (activo.idBodega().equals(request.idBodegaDestino())) throw conflicto("La ubicación destino coincide con la ubicación actual.");
        if (!repository.existeBodega(request.idBodegaDestino())) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Bodega destino no encontrada");
        if ("Asignado".equals(activo.estado()) || "Dado de Baja".equals(activo.estado())) throw conflicto("El estado del activo no permite el traslado entre bodegas.");
        if (repository.tieneAsignacionVigente(id)) throw conflicto("El activo tiene una asignación vigente.");
        String origen = nombreBodega(activo.idBodega());
        String destino = nombreBodega(request.idBodegaDestino());
        repository.actualizarEstadoUbicacion(id, activo.estado(), request.idBodegaDestino());
        String nota = "Origen: " + origen + "\nDestino: " + destino + "\nMotivo: " + limpiar(request.motivo()) +
                "\nObservación: " + limpiar(request.observacion());
        historialService.registrarMovimiento(id, ActorActual.idFuncionario(), request.idBodegaDestino(), "Traslado_Bodega", nota);
        return operacion(id);
    }

    @Transactional
    public OperacionBodegaDto iniciarReparacion(Integer id, ObservacionRequest request) {
        ActivoLock activo = bloquear(id);
        if (activo.idBodega() == null || !("En Bodega".equals(activo.estado()) || "Disponible".equals(activo.estado()))) {
            throw conflicto("Solo se puede iniciar reparación para un activo operativo almacenado en una bodega.");
        }
        if (repository.tieneAsignacionVigente(id)) throw conflicto("El activo tiene una asignación vigente.");
        repository.actualizarEstadoUbicacion(id, "En Mantención", activo.idBodega());
        historialService.registrarMovimiento(id, ActorActual.idFuncionario(), activo.idBodega(), "Mantencion",
                "Inicio de reparación\nObservación técnica: " + limpiar(request.observacion()));
        return operacion(id);
    }

    @Transactional
    public OperacionBodegaDto finalizarReparacion(Integer id, ObservacionRequest request) {
        ActivoLock activo = bloquear(id);
        if (!"En Mantención".equals(activo.estado()) || activo.idBodega() == null) {
            throw conflicto("El activo debe estar en reparación y físicamente ubicado en una bodega.");
        }
        repository.actualizarEstadoUbicacion(id, "Disponible", activo.idBodega());
        historialService.registrarMovimiento(id, ActorActual.idFuncionario(), activo.idBodega(), "Mantencion",
                "Fin de reparación\nObservación técnica: " + limpiar(request.observacion()));
        return operacion(id);
    }

    @Transactional
    public OperacionBodegaDto salidaStock(Integer id, ObservacionRequest request) {
        ActivoLock activo = bloquear(id);
        if (activo.idBodega() == null || !("En Bodega".equals(activo.estado()) || "Disponible".equals(activo.estado()))) {
            throw conflicto("El activo debe estar almacenado y operativo para ingresar al stock.");
        }
        if (repository.tieneAsignacionVigente(id)) throw conflicto("El activo tiene una asignación vigente.");
        Integer bodegaOrigen = activo.idBodega();
        repository.actualizarEstadoUbicacion(id, "Disponible", null);
        historialService.registrarMovimiento(id, ActorActual.idFuncionario(), bodegaOrigen, "Salida_Stock",
                "Origen: " + nombreBodega(bodegaOrigen) + "\nDestino: Stock operativo\nObservación: " + limpiar(request.observacion()));
        return operacion(id);
    }

    @Transactional
    public OperacionBodegaDto darDeBaja(Integer id, BajaActivoRequest request) {
        ActivoLock activo = bloquear(id);
        if (activo.idBodega() == null || !("En Bodega".equals(activo.estado()) || "Disponible".equals(activo.estado()))) {
            throw conflicto("La baja requiere un activo operativo almacenado en una bodega.");
        }
        if (repository.tieneAsignacionVigente(id)) throw conflicto("El activo tiene una asignación vigente.");
        Integer bodegaOrigen = activo.idBodega();
        repository.registrarResolucionBaja(id, limpiar(request.numeroResolucion()), request.fechaResolucion());
        String nota = "Motivo formal: " + limpiar(request.motivoFormal()) +
                "\nDestino: " + limpiar(request.destino()) +
                "\nResolución: " + limpiar(request.numeroResolucion()) +
                "\nFecha de resolución: " + request.fechaResolucion() +
                "\nObservación: " + limpiar(request.observacion());
        historialService.registrarMovimiento(id, ActorActual.idFuncionario(), bodegaOrigen, "Baja", nota);
        return operacion(id);
    }

    private ActivoLock bloquear(Integer id) {
        if (id == null || id < 1) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "idActivo inválido");
        ActivoLock activo = repository.bloquear(id);
        if (activo == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Activo no encontrado");
        return activo;
    }

    private ActivoRow exigirActivo(Integer id) {
        if (id == null || id < 1) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "idActivo inválido");
        ActivoRow activo = repository.obtener(id);
        if (activo == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Activo no encontrado");
        return activo;
    }

    private OperacionBodegaDto operacion(Integer id) {
        ActivoRow row = exigirActivo(id);
        return new OperacionBodegaDto(row.idActivo(), row.estadoOperativo(), etiquetaEstado(row.estadoOperativo()),
                row.idBodega(), row.ubicacionBodega());
    }

    private String nombreBodega(Integer id) {
        return repository.listarUbicaciones().stream().filter(item -> item.id().equals(id))
                .map(item -> item.nombre()).findFirst().orElse("Ubicación no informada");
    }

    private static ActivoResumenDto resumen(ActivoRow row) {
        return new ActivoResumenDto(row.idActivo(), row.identificadorVisual(), row.tipoEquipo(), row.categoriaEquipo(),
                row.marca(), row.modelo(), row.numeroSerie(), row.estadoOperativo(), etiquetaEstado(row.estadoOperativo()),
                row.fechaIngreso(), row.idBodega(), row.ubicacionBodega());
    }

    private static ActivoDetalleDto detalleDto(ActivoRow row, List<InterfazRedDto> interfaces) {
        DetalleComputadorDto detalle = row.tieneDetalleComputador() ? new DetalleComputadorDto(
                row.marcaProcesador(), row.modeloFamiliaProcesador(), row.modeloEspecificoProcesador(),
                row.memoriaRamGb(), row.almacenamientoDisco(), row.sistemaOperativo(), row.versionSo(), row.antivirus()) : null;
        return new ActivoDetalleDto(resumen(row), row.numeroResolucionBaja() == null && row.fechaResolucionBaja() == null
                ? null : new BajaResolucionDto(row.numeroResolucionBaja(), row.fechaResolucionBaja()), detalle, interfaces);
    }

    public static String etiquetaEstado(String estado) {
        return switch (estado) {
            case "En Mantención" -> "En Reparación";
            case "Disponible" -> "Operativo";
            default -> estado;
        };
    }

    private static String limpiar(String valor) { return valor == null ? "" : valor.trim(); }

    private static void validarPaginacion(int page, int size) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Paginación inválida");
    }

    private static ResponseStatusException conflicto(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
