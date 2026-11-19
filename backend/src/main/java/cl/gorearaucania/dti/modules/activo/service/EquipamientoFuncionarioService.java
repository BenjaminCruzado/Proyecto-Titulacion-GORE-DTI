package cl.gorearaucania.dti.modules.activo.service;

import cl.gorearaucania.dti.modules.activo.dto.EquipamientoFuncionarioDto;
import cl.gorearaucania.dti.modules.activo.dto.EquipamientoFuncionarioDto.ActivoAsignadoDto;
import cl.gorearaucania.dti.modules.activo.dto.EquipamientoFuncionarioDto.DetalleComputadorDto;
import cl.gorearaucania.dti.modules.activo.dto.EquipamientoFuncionarioDto.InterfazRedDto;
import cl.gorearaucania.dti.modules.activo.repository.ActivoEquipamientoRepository;
import cl.gorearaucania.dti.modules.activo.repository.ActivoEquipamientoRepository.ActivoAsignadoRow;
import cl.gorearaucania.dti.modules.activo.repository.ActivoEquipamientoRepository.InterfazRedRow;
import cl.gorearaucania.dti.modules.funcionario.repository.FuncionarioRepository;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class EquipamientoFuncionarioService {
    private final FuncionarioRepository funcionarioRepository;
    private final ActivoEquipamientoRepository activoRepository;

    public EquipamientoFuncionarioService(
            FuncionarioRepository funcionarioRepository,
            ActivoEquipamientoRepository activoRepository) {
        this.funcionarioRepository = funcionarioRepository;
        this.activoRepository = activoRepository;
    }

    @Transactional(readOnly = true)
    public EquipamientoFuncionarioDto obtener(Integer funcionarioId) {
        if (funcionarioId == null || funcionarioId < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "idFuncionario debe ser positivo");
        }
        if (!funcionarioRepository.existsById(funcionarioId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Funcionario no encontrado");
        }

        List<ActivoAsignadoRow> asignaciones = activoRepository.listarAsignacionesVigentes(funcionarioId);
        Map<Integer, List<InterfazRedDto>> interfacesPorActivo = agruparInterfaces(
                activoRepository.listarInterfaces(asignaciones.stream().map(ActivoAsignadoRow::idActivo).toList()));
        List<ActivoAsignadoDto> principales = new ArrayList<>();
        List<ActivoAsignadoDto> accesorios = new ArrayList<>();

        for (ActivoAsignadoRow asignacion : asignaciones) {
            DetalleComputadorDto detalle = asignacion.tieneDetalleComputador()
                    ? new DetalleComputadorDto(asignacion.marcaProcesador(), asignacion.modeloFamiliaProcesador(),
                    asignacion.modeloEspecificoProcesador(), asignacion.memoriaRamGb(),
                    asignacion.almacenamientoDisco(), asignacion.sistemaOperativo(),
                    asignacion.versionSo(), asignacion.antivirus())
                    : null;
            ActivoAsignadoDto activo = new ActivoAsignadoDto(
                    asignacion.idActivo(), asignacion.idAsignacion(), asignacion.identificadorVisual(),
                    asignacion.tipoEquipo(), asignacion.requiereDetalleComputador(), asignacion.categoria(),
                    asignacion.marca(), asignacion.modelo(), asignacion.numeroSerie(), asignacion.estadoOperativo(),
                    asignacion.fechaIngreso(), asignacion.fechaEntrega(), asignacion.ubicacionBodega(), detalle,
                    interfacesPorActivo.getOrDefault(asignacion.idActivo(), List.of()));
            if ("Principal".equals(asignacion.categoria())) principales.add(activo);
            else if ("Accesorio".equals(asignacion.categoria())) accesorios.add(activo);
        }

        long pendientes = activoRepository.contarPendientesRevision(funcionarioId);
        return new EquipamientoFuncionarioDto(funcionarioId, List.copyOf(principales),
                List.copyOf(accesorios), pendientes);
    }

    private static Map<Integer, List<InterfazRedDto>> agruparInterfaces(List<InterfazRedRow> interfaces) {
        Map<Integer, List<InterfazRedDto>> porActivo = new HashMap<>();
        for (InterfazRedRow interfaz : interfaces) {
            porActivo.computeIfAbsent(interfaz.idActivo(), ignored -> new ArrayList<>())
                    .add(new InterfazRedDto(interfaz.tipoInterfaz(), interfaz.direccionMac(), interfaz.direccionIp()));
        }
        return porActivo;
    }
}
