package cl.gorearaucania.dti.modules.acceso.service;

import cl.gorearaucania.dti.modules.acceso.dto.AccesoDtos.ActualizacionAccesosDto;
import cl.gorearaucania.dti.modules.acceso.dto.AccesoDtos.AccesosFuncionarioDto;
import cl.gorearaucania.dti.modules.acceso.dto.AccesoDtos.CambioAccesoDto;
import cl.gorearaucania.dti.modules.acceso.dto.AccesoDtos.CambioSolicitadoDto;
import cl.gorearaucania.dti.modules.acceso.dto.AccesoDtos.EventoHistorialAccesoDto;
import cl.gorearaucania.dti.modules.acceso.dto.AccesoDtos.GrupoCorreoAprobadoDto;
import cl.gorearaucania.dti.modules.acceso.dto.AccesoDtos.GrupoSistemaDto;
import cl.gorearaucania.dti.modules.acceso.dto.AccesoDtos.SistemaAprobadoDto;
import cl.gorearaucania.dti.modules.acceso.dto.AccesoDtos.SubgrupoSistemaDto;
import cl.gorearaucania.dti.modules.acceso.dto.AccesoDtos.SistemaDto;
import cl.gorearaucania.dti.modules.acceso.dto.AccesoDtos.ActualizarAccesosRequest;
import cl.gorearaucania.dti.modules.acceso.repository.AccesoRepository;
import cl.gorearaucania.dti.modules.acceso.repository.AccesoRepository.AccesoActualRow;
import cl.gorearaucania.dti.modules.acceso.repository.AccesoRepository.AuditoriaInsertada;
import cl.gorearaucania.dti.modules.acceso.repository.AccesoRepository.HistorialRawRow;
import cl.gorearaucania.dti.modules.acceso.repository.AccesoRepository.SistemaAccesoRow;
import cl.gorearaucania.dti.modules.funcionario.dto.PaginaDto;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.LinkedHashSet;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AccesoService {
    private static final String RUT_RESPONSABLE_TECNICO = "20354384-1";
    private static final int MAX_PAGE_SIZE = 100;

    private final AccesoRepository repository;
    private final ObjectMapper objectMapper;

    public AccesoService(AccesoRepository repository) {
        this.repository = repository;
        this.objectMapper = new ObjectMapper();
    }

    @Transactional(readOnly = true)
    public AccesosFuncionarioDto obtenerAccesos(Integer funcionarioId, boolean modoEdicion) {
        validarFuncionario(funcionarioId);
        return agrupar(funcionarioId, repository.listarSistemas(funcionarioId, modoEdicion));
    }

    @Transactional
    public ActualizacionAccesosDto actualizar(Integer funcionarioId, ActualizarAccesosRequest request) {
        try {
            return actualizarTransaccional(funcionarioId, request);
        } catch (DuplicateKeyException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "El acceso ya existe para este funcionario y sistema; recarga la ficha e intenta nuevamente.", exception);
        }
    }

    private ActualizacionAccesosDto actualizarTransaccional(Integer funcionarioId, ActualizarAccesosRequest request) {
        validarFuncionario(funcionarioId);
        List<CambioSolicitadoDto> solicitudes = request.cambios();
        Set<Integer> idsUnicos = new HashSet<>();
        for (CambioSolicitadoDto cambio : solicitudes) {
            if (!idsUnicos.add(cambio.idSistema())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "idSistema no puede repetirse en cambios");
            }
        }

        List<SistemaAccesoRow> catalogo = repository.listarSistemas(funcionarioId, true);
        Map<Integer, SistemaAccesoRow> sistemas = new HashMap<>();
        catalogo.forEach(sistema -> sistemas.put(sistema.idSistema(), sistema));
        for (CambioSolicitadoDto cambio : solicitudes) {
            if (!sistemas.containsKey(cambio.idSistema())) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "No existe el sistema " + cambio.idSistema());
            }
        }

        List<Integer> sistemaIds = solicitudes.stream().map(CambioSolicitadoDto::idSistema).toList();
        Map<Integer, AccesoActualRow> actuales = repository.obtenerAccesos(funcionarioId, sistemaIds);
        List<CambioAccesoDto> cambiosEfectivos = new ArrayList<>();
        for (CambioSolicitadoDto solicitud : solicitudes) {
            SistemaAccesoRow sistema = sistemas.get(solicitud.idSistema());
            AccesoActualRow acceso = actuales.get(solicitud.idSistema());
            String actual = acceso == null ? "Deshabilitado" : acceso.estadoAcceso();
            if (!actual.equals(solicitud.estadoAnterior())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "El estado de " + sistema.nombreSistema() + " cambió; recarga la ficha antes de guardar.");
            }
            if (actual.equals(solicitud.estadoNuevo())) continue;
            if (!"Activo".equals(sistema.estadoSistema())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "El sistema " + sistema.nombreSistema() + " está inactivo y no puede modificarse.");
            }
            cambiosEfectivos.add(new CambioAccesoDto(sistema.idSistema(), sistema.nombreSistema(),
                    actual, solicitud.estadoNuevo()));
        }

        if (cambiosEfectivos.isEmpty()) {
            return new ActualizacionAccesosDto(funcionarioId, null, null, List.of());
        }

        Integer responsableId = repository.resolverFuncionarioTecnico(RUT_RESPONSABLE_TECNICO);
        if (responsableId == null) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "No se pudo identificar de forma inequívoca al funcionario técnico configurado.");
        }

        for (CambioAccesoDto cambio : cambiosEfectivos) {
            AccesoActualRow acceso = actuales.get(cambio.idSistema());
            if (acceso == null) {
                // Una fila se crea solo al habilitar por primera vez; ausencia equivale a Deshabilitado.
                if ("Habilitado".equals(cambio.estadoNuevo())) {
                    repository.crear(funcionarioId, cambio.idSistema(), responsableId, cambio.estadoNuevo());
                }
            } else {
                repository.actualizar(acceso.idAcceso(), responsableId, cambio.estadoNuevo());
            }
        }

        String json;
        try {
            json = objectMapper.writeValueAsString(Map.of(
                    "tipo", "ActualizacionAccesos",
                    "cambios", cambiosEfectivos));
        } catch (JsonProcessingException exception) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "No se pudo preparar el registro de auditoría.", exception);
        }
        AuditoriaInsertada auditoria = repository.insertarAuditoria(funcionarioId, responsableId, json);
        return new ActualizacionAccesosDto(funcionarioId, auditoria.idAuditoria(), auditoria.fecha(), cambiosEfectivos);
    }

    @Transactional(readOnly = true)
    public PaginaDto<EventoHistorialAccesoDto> historial(Integer funcionarioId, int page, int size) {
        validarFuncionario(funcionarioId);
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Paginación inválida");
        }
        long total = repository.contarEventosHistorial(funcionarioId);
        long offset = (long) page * size;
        List<HistorialRawRow> filas = repository.listarHistorial(funcionarioId, size, offset);
        Map<Integer, String> nombres = repository.buscarNombresSistemas(idsSistemasAprobados(filas));
        List<EventoHistorialAccesoDto> eventos = filas.stream().map(fila -> aEvento(fila, nombres)).toList();
        int paginas = (int) ((total + size - 1) / size);
        return new PaginaDto<>(eventos, page, size, total, paginas);
    }

    private List<Integer> idsSistemasAprobados(List<HistorialRawRow> filas) {
        Set<Integer> ids = new LinkedHashSet<>();
        try {
            for (HistorialRawRow fila : filas) {
                if (!"Aprobacion_Habilitacion".equals(fila.accion())) continue;
                JsonNode accesos = objectMapper.readTree(fila.resumenJson()).path("accesos");
                if (accesos.isArray()) for (JsonNode acceso : accesos) {
                    if (acceso.path("idSistema").canConvertToInt() && acceso.path("idSistema").asInt() > 0) {
                        ids.add(acceso.path("idSistema").asInt());
                    }
                }
            }
        } catch (JsonProcessingException exception) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "No se pudo leer un registro del historial de accesos.", exception);
        }
        return List.copyOf(ids);
    }

    private EventoHistorialAccesoDto aEvento(HistorialRawRow raw, Map<Integer, String> nombresSistemas) {
        try {
            JsonNode root = objectMapper.readTree(raw.resumenJson());
            List<CambioAccesoDto> cambios = new ArrayList<>();
            List<SistemaAprobadoDto> sistemasAprobados = new ArrayList<>();
            List<GrupoCorreoAprobadoDto> gruposCorreo = new ArrayList<>();
            boolean aprobacion = "Aprobacion_Habilitacion".equals(raw.accion());
            if (aprobacion) {
                JsonNode accesos = root.path("accesos");
                if (accesos.isArray()) {
                    for (JsonNode acceso : accesos) {
                        String observaciones = acceso.path("observaciones").asText("");
                        sistemasAprobados.add(new SistemaAprobadoDto(
                                acceso.path("idSistema").isNumber() ? acceso.path("idSistema").asInt() : null,
                                acceso.path("codigoCatalogo").asText(""),
                                acceso.path("idSistema").canConvertToInt()
                                        ? nombresSistemas.get(acceso.path("idSistema").asInt()) : null,
                                perfilesDesdeObservaciones(observaciones),
                                acceso.path("permisoCarpeta").isNull() || acceso.path("permisoCarpeta").isMissingNode()
                                        ? null : acceso.path("permisoCarpeta").asText(),
                                observaciones.isBlank() ? null : observaciones));
                    }
                }
                JsonNode grupos = objectMapper.readTree(raw.gruposCorreoJson());
                if (grupos.isArray()) {
                    for (JsonNode grupo : grupos) {
                        gruposCorreo.add(new GrupoCorreoAprobadoDto(
                                grupo.path("idGrupoCorreo").isNumber() ? grupo.path("idGrupoCorreo").asInt() : null,
                                grupo.path("nombre").isNull() || grupo.path("nombre").isMissingNode()
                                        ? null : grupo.path("nombre").asText(),
                                grupo.path("correo").isNull() || grupo.path("correo").isMissingNode()
                                        ? null : grupo.path("correo").asText()));
                    }
                }
            } else {
                JsonNode lista = root.path("cambios");
                if (lista.isArray()) {
                    for (JsonNode cambio : lista) {
                        cambios.add(new CambioAccesoDto(
                                cambio.path("idSistema").asInt(),
                                cambio.path("nombreSistema").asText(),
                                cambio.path("estadoAnterior").asText(),
                                cambio.path("estadoNuevo").asText()));
                    }
                }
            }
            return new EventoHistorialAccesoDto(raw.idAuditoria(), raw.fecha(),
                    raw.idFuncionarioTecnico(), raw.funcionarioTecnico(),
                    aprobacion ? "APROBACION_SOLICITUD" : "EDICION_DIRECTA", raw.accion(),
                    raw.codigoSolicitud(), raw.tipoSolicitud(), cambios, sistemasAprobados, gruposCorreo);
        } catch (JsonProcessingException exception) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "No se pudo leer un registro del historial de accesos.", exception);
        }
    }

    private static List<String> perfilesDesdeObservaciones(String observaciones) {
        String prefijo = "Perfiles habilitados:";
        if (observaciones == null || !observaciones.startsWith(prefijo)) return List.of();
        return java.util.Arrays.stream(observaciones.substring(prefijo.length()).split(";"))
                .map(String::trim).filter(perfil -> !perfil.isBlank()).toList();
    }

    private void validarFuncionario(Integer funcionarioId) {
        if (funcionarioId == null || funcionarioId < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "idFuncionario debe ser positivo");
        }
        if (!repository.existeFuncionario(funcionarioId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Funcionario no encontrado");
        }
    }

    private static AccesosFuncionarioDto agrupar(Integer funcionarioId, List<SistemaAccesoRow> sistemas) {
        Map<String, List<SistemaAccesoRow>> porGrupo = new TreeMap<>();
        sistemas.forEach(sistema -> porGrupo.computeIfAbsent(sistema.grupo(), ignored -> new ArrayList<>()).add(sistema));
        List<GrupoSistemaDto> grupos = porGrupo.entrySet().stream().map(entry -> {
            List<SistemaDto> directos = entry.getValue().stream()
                    .filter(sistema -> sistema.subgrupo() == null)
                    .map(AccesoService::aSistema).toList();
            Map<String, List<SistemaDto>> porSubgrupo = new TreeMap<>();
            entry.getValue().stream().filter(sistema -> sistema.subgrupo() != null)
                    .forEach(sistema -> porSubgrupo.computeIfAbsent(sistema.subgrupo(), ignored -> new ArrayList<>())
                            .add(aSistema(sistema)));
            List<SubgrupoSistemaDto> subgrupos = porSubgrupo.entrySet().stream()
                    .map(subgrupo -> new SubgrupoSistemaDto(subgrupo.getKey(), List.copyOf(subgrupo.getValue())))
                    .toList();
            return new GrupoSistemaDto(entry.getKey(), directos, subgrupos);
        }).toList();
        return new AccesosFuncionarioDto(funcionarioId, grupos);
    }

    private static SistemaDto aSistema(SistemaAccesoRow sistema) {
        return new SistemaDto(sistema.idSistema(), sistema.codigoCatalogo(), sistema.nombreSistema(),
                sistema.descripcion(), sistema.estadoSistema(), sistema.estadoAcceso());
    }
}
