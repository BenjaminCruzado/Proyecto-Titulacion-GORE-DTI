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
import cl.gorearaucania.dti.modules.activo.dto.BodegaDtos.SalidaStockRequest;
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
    public PaginaDto<ActivoResumenDto> listar(Integer ubicacionId, String categoria, String tipoEquipo, String estado,
                                               String q, int page, int size) {
        validarPaginacion(page, size);
        int location = ubicacionId == null ? 0 : ubicacionId;
        if (location < 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "idBodega inválido");
        long total = repository.contar(location, categoria, tipoEquipo, estado, q);
        List<ActivoResumenDto> items = repository.listar(location, categoria, tipoEquipo, estado, q, size, (long) page * size)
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
        return new CatalogosBodegaDto(repository.listarUbicaciones(), repository.listarCategorias(), repository.listarTiposEquipo());
    }

    @Transactional(readOnly = true)
    public MetricasBodegaDto metricas(String categoria) {
        String filtroCategoria = categoria == null || categoria.isBlank() ? null : categoria.trim();
        return new MetricasBodegaDto(repository.conteoUbicacion(filtroCategoria), repository.conteoCategoria(),
                repository.conteoMarca(filtroCategoria), repository.conteoTipoEquipo(filtroCategoria),
                repository.conteoMarcasPorBodega(filtroCategoria),
                repository.conteoUbicacionCategoria(filtroCategoria), repository.conteoTipoPorUbicacion(filtroCategoria),
                repository.conteoMarcaPorUbicacionCategoria(filtroCategoria),
                repository.contarEnReparacion(), repository.contarStockOperativo());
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
        StringBuilder notaBuilder = new StringBuilder(desdeAsignacion
                ? "Devolución a Bodega desde asignación vigente\nFuncionario: " + asignacion.funcionario()
                : "Ingreso a Bodega desde stock operativo");
        String motivo = limpiar(request.motivo());
        if (!motivo.isBlank()) notaBuilder.append("\nMotivo: ").append(motivo);
        notaBuilder.append("\nObservación: ").append(limpiar(request.observacion()));
        String nota = notaBuilder.toString();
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
        String motivo = request.motivo() == null || request.motivo().isBlank() ? "" : "\nMotivo: " + limpiar(request.motivo());
        String nota = "Origen: " + origen + "\nDestino: " + destino + motivo +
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
        return operacion(id);
    }

    @Transactional
    public OperacionBodegaDto finalizarReparacion(Integer id, ObservacionRequest request) {
        ActivoLock activo = bloquear(id);
        if (!"En Mantención".equals(activo.estado()) || activo.idBodega() == null) {
            throw conflicto("El activo debe estar en reparación y físicamente ubicado en una bodega.");
        }
        repository.actualizarEstadoUbicacion(id, "Disponible", activo.idBodega());
        return operacion(id);
    }

    @Transactional
    public OperacionBodegaDto salidaStock(Integer id, SalidaStockRequest request) {
        ActivoLock activo = bloquear(id);
        if (activo.idBodega() == null || !("En Bodega".equals(activo.estado()) || "Disponible".equals(activo.estado())
                || "En Mantención".equals(activo.estado()))) {
            throw conflicto("El activo debe estar almacenado y operativo para ingresar al stock.");
        }
        if (repository.tieneAsignacionVigente(id)) throw conflicto("El activo tiene una asignación vigente.");
        String observacion = limpiar(request.observacion());
        if (request.esReparacionMantenimiento() && observacion.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La observación es obligatoria para registrar una reparación o mantenimiento técnico.");
        }
        if ("En Mantención".equals(activo.estado()) && !request.esReparacionMantenimiento()) {
            throw conflicto("Confirma la reparación o el mantenimiento técnico antes de enviar el activo a Stock operativo.");
        }
        Integer bodegaOrigen = activo.idBodega();
        repository.actualizarEstadoUbicacion(id, "Disponible", null);
        historialService.registrarMovimiento(id, ActorActual.idFuncionario(), bodegaOrigen, "Salida_Stock",
                "Origen: " + nombreBodega(bodegaOrigen) + "\nDestino: Stock operativo"
                        + (observacion.isBlank() ? "" : "\nObservación: " + observacion));
        return operacion(id);
    }

    /** Compatibilidad para llamadas internas anteriores que solo enviaban observación. */
    @Transactional
    public OperacionBodegaDto salidaStock(Integer id, ObservacionRequest request) {
        return salidaStock(id, new SalidaStockRequest(request.observacion(), false));
    }

    @Transactional
    public OperacionBodegaDto darDeBaja(Integer id, BajaActivoRequest request) {
        ActivoLock activo = bloquear(id);
        if (activo.idBodega() == null || !("En Bodega".equals(activo.estado()) || "Disponible".equals(activo.estado()))) {
            throw conflicto("La baja requiere un activo operativo almacenado en una bodega.");
        }
        if (repository.tieneAsignacionVigente(id)) throw conflicto("El activo tiene una asignación vigente.");
        Integer bodegaOrigen = activo.idBodega();
        String numeroResolucion = request.numeroResolucion() == null || request.numeroResolucion().isBlank()
                ? null : request.numeroResolucion().trim();
        String destino = request.destino() == null || request.destino().isBlank()
                ? null : request.destino().trim();
        repository.registrarResolucionBaja(id, numeroResolucion, request.fechaResolucion());
        StringBuilder notaBuilder = new StringBuilder("Motivo formal: ").append(limpiar(request.motivoFormal()));
        if (destino != null) notaBuilder.append("\nDestino: ").append(destino);
        if (numeroResolucion != null) notaBuilder.append("\nResolución: ").append(numeroResolucion);
        notaBuilder.append("\nFecha de resolución: ").append(request.fechaResolucion());
        if (request.observacion() != null && !request.observacion().isBlank()) {
            notaBuilder.append("\nObservación: ").append(request.observacion().trim());
        }
        String nota = notaBuilder.toString();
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
                row.fechaIngreso(), row.idBodega(), row.ubicacionBodega(), row.ultimaObservacion());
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
