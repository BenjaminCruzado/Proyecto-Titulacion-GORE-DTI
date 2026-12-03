package cl.gorearaucania.dti.modules.acceso.service;

import cl.gorearaucania.dti.modules.acceso.dto.AccesoDtos.ActualizacionAccesosDto;
import cl.gorearaucania.dti.modules.acceso.dto.AccesoDtos.AccesosFuncionarioDto;
import cl.gorearaucania.dti.modules.acceso.dto.AccesoDtos.CambioAccesoDto;
import cl.gorearaucania.dti.modules.acceso.dto.AccesoDtos.CambioSolicitadoDto;
import cl.gorearaucania.dti.modules.acceso.dto.AccesoDtos.CambioPerfilesDto;
import cl.gorearaucania.dti.modules.acceso.dto.AccesoDtos.CambioPerfilesHistorialDto;
import cl.gorearaucania.dti.modules.acceso.dto.AccesoDtos.CambioPermisoCarpetaDto;
import cl.gorearaucania.dti.modules.acceso.dto.AccesoDtos.CambioPermisoCarpetaHistorialDto;
import cl.gorearaucania.dti.modules.acceso.dto.AccesoDtos.CambioGrupoCorreoDto;
import cl.gorearaucania.dti.modules.acceso.dto.AccesoDtos.CambioGrupoCorreoHistorialDto;
import cl.gorearaucania.dti.modules.acceso.dto.AccesoDtos.EventoHistorialAccesoDto;
import cl.gorearaucania.dti.modules.acceso.dto.AccesoDtos.GrupoCorreoAprobadoDto;
import cl.gorearaucania.dti.modules.acceso.dto.AccesoDtos.GrupoSistemaDto;
import cl.gorearaucania.dti.modules.acceso.dto.AccesoDtos.GrupoCorreoFuncionarioDto;
import cl.gorearaucania.dti.modules.acceso.dto.AccesoDtos.SistemaAprobadoDto;
import cl.gorearaucania.dti.modules.acceso.dto.AccesoDtos.SubgrupoSistemaDto;
import cl.gorearaucania.dti.modules.acceso.dto.AccesoDtos.SistemaDto;
import cl.gorearaucania.dti.modules.acceso.dto.AccesoDtos.MethasysPerfilAsignadoDto;
import cl.gorearaucania.dti.modules.acceso.dto.AccesoDtos.ActualizarAccesosRequest;
import cl.gorearaucania.dti.modules.acceso.repository.AccesoRepository;
import cl.gorearaucania.dti.security.ActorActual;
import cl.gorearaucania.dti.modules.acceso.repository.AccesoRepository.AccesoActualRow;
import cl.gorearaucania.dti.modules.acceso.repository.AccesoRepository.AuditoriaInsertada;
import cl.gorearaucania.dti.modules.acceso.repository.AccesoRepository.HistorialRawRow;
import cl.gorearaucania.dti.modules.acceso.repository.AccesoRepository.SistemaAccesoRow;
import cl.gorearaucania.dti.modules.acceso.repository.AccesoRepository.MethasysAsignadoRow;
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
import java.util.LinkedHashMap;
import java.util.Objects;
import java.util.Comparator;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AccesoService {
    private static final int MAX_PAGE_SIZE = 100;
    private static final String PREFIJO_PERFILES = "Perfiles habilitados:";
    private static final Map<String, Integer> ORDEN_GRUPOS = Map.of(
            "Accesos generales", 0,
            "Intranet institucional", 1,
            "Methasys", 2,
            "Plataformas institucionales", 3,
            "Otras plataformas institucionales", 4);
    private static final Map<Integer, String> PLATAFORMAS_PERFILES = Map.of(
            97, "APP-001", 98, "APP-002", 100, "APP-004", 101, "APP-005", 102, "APP-006");
    private final AccesoRepository repository;
    private final ObjectMapper objectMapper;

    public AccesoService(AccesoRepository repository) {
        this.repository = repository;
        this.objectMapper = new ObjectMapper();
    }

    @Transactional(readOnly = true)
    public AccesosFuncionarioDto obtenerAccesos(Integer funcionarioId, boolean modoEdicion) {
        validarFuncionario(funcionarioId);
        return agrupar(funcionarioId, repository.listarSistemas(funcionarioId, modoEdicion),
                repository.listarGruposCorreo(funcionarioId, modoEdicion));
    }

    @Transactional(readOnly = true)
    public AccesosFuncionarioDto obtenerCatalogoCompleto() {
        return agrupar(null, repository.listarSistemas(null, true), List.of());
    }

    @Transactional(readOnly = true)
    public List<MethasysPerfilAsignadoDto> listarMethasysHabilitados(Integer funcionarioId) {
        validarFuncionario(funcionarioId);
        return repository.buscarMethasysHabilitados(funcionarioId).stream()
                .map(AccesoService::aMethasysAsignado).toList();
    }

    private static MethasysPerfilAsignadoDto aMethasysAsignado(MethasysAsignadoRow row) {
        return new MethasysPerfilAsignadoDto(row.idSistema(), row.codigoCatalogo(), row.subgrupo(),
                row.nombreSistema(), row.estadoSistema());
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
        String estadoFuncionario = repository.bloquearEstadoFuncionario(funcionarioId);
        if (!"Activo".equals(estadoFuncionario)) throw new ResponseStatusException(HttpStatus.CONFLICT,
                "No se pueden modificar accesos de un funcionario que no está Activo.");
        List<CambioSolicitadoDto> solicitudes = request.cambios() == null ? List.of() : request.cambios();
        List<CambioPerfilesDto> solicitudesPerfiles = request.perfiles() == null ? List.of() : request.perfiles();
        List<CambioPermisoCarpetaDto> solicitudesPermisos = request.permisosCarpeta() == null
                ? List.of() : request.permisosCarpeta();
        List<CambioGrupoCorreoDto> solicitudesGruposCorreo = request.gruposCorreo() == null
                ? List.of() : request.gruposCorreo();
        if (solicitudes.isEmpty() && solicitudesPerfiles.isEmpty() && solicitudesPermisos.isEmpty()
                && solicitudesGruposCorreo.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Debe indicar cambios de acceso o perfiles.");
        }
        Set<Integer> idsUnicos = new HashSet<>();
        for (CambioSolicitadoDto cambio : solicitudes) {
            if (!idsUnicos.add(cambio.idSistema())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "idSistema no puede repetirse en cambios");
            }
        }
        Set<Integer> idsPerfilesUnicos = new HashSet<>();
        for (CambioPerfilesDto cambio : solicitudesPerfiles) {
            if (!idsPerfilesUnicos.add(cambio.idSistema())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "idSistema no puede repetirse en perfiles");
            }
        }
        Set<Integer> idsAccesoUnicos = new HashSet<>();
        for (CambioPermisoCarpetaDto cambio : solicitudesPermisos) {
            if (!idsAccesoUnicos.add(cambio.idAcceso())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "idAcceso no puede repetirse en permisosCarpeta");
            }
        }
        Set<Integer> grupoCorreoIdsUnicos = new HashSet<>();
        for (CambioGrupoCorreoDto cambio : solicitudesGruposCorreo) {
            if (!grupoCorreoIdsUnicos.add(cambio.idGrupoCorreo())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "idGrupoCorreo no puede repetirse en gruposCorreo");
            }
        }

        Map<Integer, GrupoCorreoFuncionarioDto> gruposCorreoCatalogo = new HashMap<>();
        repository.listarGruposCorreo(funcionarioId, true).forEach(grupo -> gruposCorreoCatalogo.put(grupo.idGrupoCorreo(), grupo));
        List<CambioGrupoCorreoHistorialDto> gruposCorreoEfectivos = new ArrayList<>();
        for (CambioGrupoCorreoDto cambio : solicitudesGruposCorreo) {
            GrupoCorreoFuncionarioDto grupo = gruposCorreoCatalogo.get(cambio.idGrupoCorreo());
            if (grupo == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                    "No existe el grupo de correo " + cambio.idGrupoCorreo() + ".");
            if (!grupo.estadoAcceso().equals(cambio.estadoAnterior())) throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "El estado del grupo de correo " + grupo.nombre() + " cambió; recarga los accesos antes de guardar.");
            if (!cambio.estadoAnterior().equals(cambio.estadoNuevo())) {
                gruposCorreoEfectivos.add(new CambioGrupoCorreoHistorialDto(grupo.idGrupoCorreo(), grupo.nombre(),
                        grupo.correo(), cambio.estadoAnterior(), cambio.estadoNuevo()));
            }
        }

        List<SistemaAccesoRow> catalogo = repository.listarSistemas(funcionarioId, true);
        Map<Integer, SistemaAccesoRow> sistemas = new HashMap<>();
        catalogo.forEach(sistema -> sistemas.put(sistema.idSistema(), sistema));
        for (CambioSolicitadoDto cambio : solicitudes) {
            SistemaAccesoRow sistema = sistemas.get(cambio.idSistema());
            if (sistema == null) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "No existe el sistema " + cambio.idSistema());
            }
            boolean cambiaEstado = !cambio.estadoAnterior().equals(cambio.estadoNuevo());
            if (!sistema.esCarpetaCompartida() && cambio.permisoCarpetaNuevo() != null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Solo una carpeta compartida puede recibir un permiso de carpeta.");
            }
            if (sistema.esCarpetaCompartida() && cambiaEstado) {
                if ("Habilitado".equals(cambio.estadoNuevo()) && !permisoCarpetaValido(cambio.permisoCarpetaNuevo())) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                            "Selecciona LECTURA o LECTURA Y ESCRITURA para habilitar " + sistema.nombreSistema() + ".");
                }
                if ("Deshabilitado".equals(cambio.estadoNuevo()) && cambio.permisoCarpetaNuevo() != null) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                            "Al deshabilitar una carpeta su permiso debe quedar vacío.");
                }
            } else if (cambio.permisoCarpetaNuevo() != null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "El permiso de carpeta solo se entrega al cambiar el estado de una carpeta.");
            }
        }
        for (CambioPerfilesDto cambio : solicitudesPerfiles) {
            if (!sistemas.containsKey(cambio.idSistema())) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "No existe el sistema " + cambio.idSistema());
            }
        }

        Map<Integer, SistemaAccesoRow> sistemasPorAcceso = new HashMap<>();
        catalogo.stream().filter(sistema -> sistema.idAcceso() != null)
                .forEach(sistema -> sistemasPorAcceso.put(sistema.idAcceso(), sistema));
        List<CambioPermisoCarpetaHistorialDto> permisosEfectivos = new ArrayList<>();
        for (CambioPermisoCarpetaDto solicitud : solicitudesPermisos) {
            SistemaAccesoRow sistema = sistemasPorAcceso.get(solicitud.idAcceso());
            if (sistema == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                    "No existe un permiso de carpeta para el funcionario indicado con idAcceso " + solicitud.idAcceso() + ".");
            if (sistema.permisoCarpeta() == null) throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "El acceso no tiene un permiso de carpeta declarado y no admite edición directa.");
            if (!permisoCarpetaValido(solicitud.permisoAnterior())
                    || !permisoCarpetaValido(solicitud.permisoNuevo())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "El permiso de carpeta debe ser LECTURA o LECTURA Y ESCRITURA.");
            }
            if (!sistema.permisoCarpeta().equals(solicitud.permisoAnterior())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "El permiso de " + sistema.nombreSistema() + " cambió; recarga los accesos antes de guardar.");
            }
            if (!solicitud.permisoAnterior().equals(solicitud.permisoNuevo())) {
                if (!sistema.esCarpetaCompartida() || !"Habilitado".equals(sistema.estadoAcceso())) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Solo se puede editar el permiso de una carpeta compartida habilitada.");
                }
                permisosEfectivos.add(new CambioPermisoCarpetaHistorialDto(sistema.idAcceso(), sistema.idSistema(),
                        sistema.nombreSistema(), solicitud.permisoAnterior(), solicitud.permisoNuevo()));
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
        Set<Integer> sistemasConCambioEstado = cambiosEfectivos.stream().map(CambioAccesoDto::idSistema)
                .collect(java.util.stream.Collectors.toSet());
        for (CambioPermisoCarpetaDto solicitud : solicitudesPermisos) {
            SistemaAccesoRow sistema = sistemasPorAcceso.get(solicitud.idAcceso());
            if (sistema != null && sistemasConCambioEstado.contains(sistema.idSistema())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "No envíes un cambio directo de permiso junto con el cambio de estado de la misma carpeta.");
            }
        }

        List<CambioPerfilesDto> perfilesEfectivos = new ArrayList<>();
        Map<Integer, String> observacionesAnteriores = new HashMap<>();
        Map<Integer, CambioPerfilesDto> perfilesPorSistema = new HashMap<>();
        for (CambioPerfilesDto solicitud : solicitudesPerfiles) {
            SistemaAccesoRow sistema = sistemas.get(solicitud.idSistema());
            String codigoEsperado = PLATAFORMAS_PERFILES.get(solicitud.idSistema());
            if (codigoEsperado == null || !codigoEsperado.equals(sistema.codigoCatalogo())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "El sistema no corresponde a una de las plataformas configuradas para perfiles.");
            }
            if (!"Activo".equals(sistema.estadoSistema())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "El sistema " + sistema.nombreSistema() + " está inactivo y no puede modificarse.");
            }
            List<String> permitidos = PlataformaPerfilCatalogo.perfiles(codigoEsperado);
            if (sistema.observaciones() != null && !sistema.observaciones().isBlank()
                    && !sistema.observaciones().startsWith(PREFIJO_PERFILES)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "El contenido almacenado no usa el formato de perfiles de Janis y no se modificó.");
            }
            List<String> actualesPerfiles = parsearPerfiles(sistema.observaciones());
            validarPerfilesCatalogo(actualesPerfiles, permitidos, "almacenados");
            validarPerfilesCatalogo(solicitud.perfilesAnteriores(), permitidos, "originales");
            validarPerfilesCatalogo(solicitud.perfilesNuevos(), permitidos, "seleccionados");
            if (!normalizarPerfiles(actualesPerfiles, permitidos)
                    .equals(normalizarPerfiles(solicitud.perfilesAnteriores(), permitidos))) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Los perfiles de " + sistema.nombreSistema() + " cambiaron; recarga la ficha antes de guardar.");
            }
            List<String> antes = normalizarPerfiles(actualesPerfiles, permitidos);
            List<String> despues = normalizarPerfiles(solicitud.perfilesNuevos(), permitidos);
            perfilesPorSistema.put(solicitud.idSistema(), new CambioPerfilesDto(solicitud.idSistema(), antes, despues));
            if (!antes.equals(despues)) {
                perfilesEfectivos.add(new CambioPerfilesDto(solicitud.idSistema(), antes, despues));
                observacionesAnteriores.put(solicitud.idSistema(), sistema.observaciones());
            }
        }

        Set<Integer> plataformasAfectadas = new HashSet<>();
        solicitudes.forEach(cambio -> {
            if (esPlataformaConPerfiles(sistemas.get(cambio.idSistema()))) plataformasAfectadas.add(cambio.idSistema());
        });
        solicitudesPerfiles.forEach(cambio -> plataformasAfectadas.add(cambio.idSistema()));
        for (Integer idSistema : plataformasAfectadas) {
            SistemaAccesoRow sistema = sistemas.get(idSistema);
            String codigo = PLATAFORMAS_PERFILES.get(idSistema);
            if (sistema == null || codigo == null || !codigo.equals(sistema.codigoCatalogo())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "El sistema no corresponde a una de las plataformas configuradas para perfiles.");
            }
            if (sistema.observaciones() != null && !sistema.observaciones().isBlank()
                    && !sistema.observaciones().startsWith(PREFIJO_PERFILES)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "El contenido almacenado no usa el formato de perfiles de Janis y no se modificó.");
            }
            List<String> perfilesActuales = parsearPerfiles(sistema.observaciones());
            validarPerfilesCatalogo(perfilesActuales, PlataformaPerfilCatalogo.perfiles(codigo), "almacenados");
            String estadoActual = sistema.estadoAcceso();
            CambioAccesoDto estadoEfectivo = cambiosEfectivos.stream()
                    .filter(cambio -> cambio.idSistema().equals(idSistema)).findFirst().orElse(null);
            String estadoFinal = estadoEfectivo == null ? estadoActual : estadoEfectivo.estadoNuevo();
            CambioPerfilesDto perfilesFinales = perfilesPorSistema.get(idSistema);
            List<String> perfilesFinalesLista = perfilesFinales == null ? perfilesActuales : perfilesFinales.perfilesNuevos();

            if ("Habilitado".equals(estadoFinal) && perfilesFinalesLista.isEmpty()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Para habilitar " + sistema.nombreSistema() + ", debes seleccionar al menos un perfil.");
            }
            if ("Deshabilitado".equals(estadoFinal) && !perfilesFinalesLista.isEmpty()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Para deshabilitar " + sistema.nombreSistema() + ", debes quitar todos sus perfiles.");
            }
        }

        if (cambiosEfectivos.isEmpty() && perfilesEfectivos.isEmpty() && permisosEfectivos.isEmpty()
                && gruposCorreoEfectivos.isEmpty()) {
            return new ActualizacionAccesosDto(funcionarioId, null, null, List.of(), List.of());
        }

        Integer responsableId = ActorActual.idFuncionario();

        for (CambioAccesoDto cambio : cambiosEfectivos) {
            AccesoActualRow acceso = actuales.get(cambio.idSistema());
            SistemaAccesoRow sistema = sistemas.get(cambio.idSistema());
            if (sistema.esCarpetaCompartida()) {
                CambioSolicitadoDto solicitud = solicitudes.stream()
                        .filter(item -> item.idSistema().equals(cambio.idSistema())).findFirst().orElseThrow();
                String permisoNuevo = "Habilitado".equals(cambio.estadoNuevo()) ? solicitud.permisoCarpetaNuevo() : null;
                if (acceso == null) {
                    if (!"Habilitado".equals(cambio.estadoNuevo())) {
                        throw new ResponseStatusException(HttpStatus.CONFLICT,
                                "No se puede deshabilitar " + sistema.nombreSistema() + " porque no tiene un acceso registrado.");
                    }
                    Integer idAccesoCreado = repository.crearCarpetaCompartida(funcionarioId, sistema.idSistema(),
                            responsableId, permisoNuevo);
                    permisosEfectivos.add(new CambioPermisoCarpetaHistorialDto(idAccesoCreado, sistema.idSistema(),
                            sistema.nombreSistema(), null, permisoNuevo));
                    continue;
                }
                if (sistema.idAcceso() == null || !sistema.idAcceso().equals(acceso.idAcceso())) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "El acceso de " + sistema.nombreSistema() + " cambió; recarga los accesos antes de guardar.");
                }
                permisosEfectivos.add(new CambioPermisoCarpetaHistorialDto(acceso.idAcceso(), sistema.idSistema(),
                        sistema.nombreSistema(), sistema.permisoCarpeta(), permisoNuevo));
                int actualizadas = repository.actualizarEstadoPermisoCarpeta(funcionarioId, sistema.idAcceso(),
                        responsableId, cambio.estadoAnterior(), cambio.estadoNuevo(), sistema.permisoCarpeta(), permisoNuevo);
                if (actualizadas != 1) throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "El acceso o permiso de " + sistema.nombreSistema() + " cambió; recarga los accesos antes de guardar.");
                continue;
            }
            if (acceso == null) {
                // Una fila se crea solo al habilitar por primera vez; ausencia equivale a Deshabilitado.
                if ("Habilitado".equals(cambio.estadoNuevo())) {
                    repository.crear(funcionarioId, cambio.idSistema(), responsableId, cambio.estadoNuevo());
                }
            } else {
                repository.actualizar(acceso.idAcceso(), responsableId, cambio.estadoNuevo());
            }
        }

        for (CambioPerfilesDto cambio : perfilesEfectivos) {
            String observacionesNuevas = cambio.perfilesNuevos().isEmpty()
                    ? null : PREFIJO_PERFILES + " " + String.join("; ", cambio.perfilesNuevos());
            int actualizadas = repository.actualizarPerfiles(funcionarioId, cambio.idSistema(), responsableId,
                    observacionesAnteriores.get(cambio.idSistema()), observacionesNuevas);
            if (actualizadas != 1) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Los perfiles de " + sistemas.get(cambio.idSistema()).nombreSistema()
                                + " cambiaron; recarga la ficha antes de guardar.");
            }
        }

        for (CambioPermisoCarpetaHistorialDto cambio : permisosEfectivos) {
            if (cambiosEfectivos.stream().anyMatch(estado -> estado.idSistema().equals(cambio.idSistema()))) continue;
            int actualizadas = repository.actualizarPermisoCarpeta(funcionarioId, cambio.idAcceso(),
                    cambio.permisoAnterior(), cambio.permisoNuevo());
            if (actualizadas != 1) throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "El permiso de " + cambio.nombreSistema() + " cambió; recarga los accesos antes de guardar.");
        }

        for (CambioGrupoCorreoHistorialDto cambio : gruposCorreoEfectivos) {
            int actualizados = "Habilitado".equals(cambio.estadoNuevo())
                    ? repository.habilitarGrupoCorreo(funcionarioId, cambio.idGrupoCorreo())
                    : repository.deshabilitarGrupoCorreo(funcionarioId, cambio.idGrupoCorreo());
            if (actualizados != 1) throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "El grupo de correo " + cambio.nombre() + " cambió; recarga los accesos antes de guardar.");
        }

        String json;
        try {
            Map<String, Object> resumen = new LinkedHashMap<>();
            resumen.put("tipo", "ActualizacionAccesos");
            resumen.put("cambios", cambiosEfectivos);
            if (!perfilesEfectivos.isEmpty()) resumen.put("perfiles", perfilesEfectivos);
            if (!permisosEfectivos.isEmpty()) resumen.put("permisosCarpeta", permisosEfectivos);
            if (!gruposCorreoEfectivos.isEmpty()) {
                resumen.put("gruposCorreo", gruposCorreoEfectivos);
                resumen.put("gruposCorreoIds", gruposCorreoEfectivos.stream()
                        .map(CambioGrupoCorreoHistorialDto::idGrupoCorreo).toList());
            }
            json = objectMapper.writeValueAsString(resumen);
        } catch (JsonProcessingException exception) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "No se pudo preparar el registro de auditoría.", exception);
        }
        AuditoriaInsertada auditoria = repository.insertarAuditoria(funcionarioId, responsableId, json);
        return new ActualizacionAccesosDto(funcionarioId, auditoria.idAuditoria(), auditoria.fecha(),
                cambiosEfectivos, permisosEfectivos);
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
        Map<Integer, String> nombres = repository.buscarNombresSistemas(idsSistemasEnHistorial(filas));
        List<EventoHistorialAccesoDto> eventos = filas.stream().map(fila -> aEvento(fila, nombres)).toList();
        int paginas = (int) ((total + size - 1) / size);
        return new PaginaDto<>(eventos, page, size, total, paginas);
    }

    private List<Integer> idsSistemasEnHistorial(List<HistorialRawRow> filas) {
        Set<Integer> ids = new LinkedHashSet<>();
        try {
            for (HistorialRawRow fila : filas) {
                JsonNode resumen = objectMapper.readTree(fila.resumenJson());
                for (String clave : List.of("accesos", "perfiles", "permisosCarpeta", "accesosDeshabilitados")) {
                    JsonNode elementos = resumen.path(clave);
                    if (!elementos.isArray()) continue;
                    for (JsonNode elemento : elementos) {
                        if (elemento.path("idSistema").canConvertToInt() && elemento.path("idSistema").asInt() > 0) {
                            ids.add(elemento.path("idSistema").asInt());
                        }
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
            List<CambioPerfilesHistorialDto> perfiles = new ArrayList<>();
            List<CambioPermisoCarpetaHistorialDto> permisosCarpeta = new ArrayList<>();
            List<CambioGrupoCorreoHistorialDto> cambiosGruposCorreo = new ArrayList<>();
            List<SistemaAprobadoDto> sistemasAprobados = new ArrayList<>();
            List<GrupoCorreoAprobadoDto> gruposCorreo = new ArrayList<>();
            boolean aprobacion = "Aprobacion_Habilitacion".equals(raw.accion());
            boolean deshabilitacion = "Aprobacion_Deshabilitacion".equals(raw.accion());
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
            } else if (deshabilitacion) {
                JsonNode revocados = root.path("accesosDeshabilitados");
                if (revocados.isArray()) for (JsonNode acceso : revocados) {
                    Integer idSistema = acceso.path("idSistema").canConvertToInt() ? acceso.path("idSistema").asInt() : null;
                    String nombre = acceso.path("nombre").asText("");
                    cambios.add(new CambioAccesoDto(idSistema, nombre, "Habilitado", "Deshabilitado"));
                    List<String> anteriores = perfilesDesdeObservaciones(acceso.path("perfiles").asText(""));
                    if (!anteriores.isEmpty()) perfiles.add(new CambioPerfilesHistorialDto(idSistema,
                            idSistema == null ? nombre : nombresSistemas.getOrDefault(idSistema, nombre), List.of(), anteriores));
                    String permiso = acceso.path("permisoCarpeta").asText("");
                    if (!permiso.isBlank()) permisosCarpeta.add(new CambioPermisoCarpetaHistorialDto(
                            acceso.path("idAcceso").asInt(), idSistema,
                            idSistema == null ? nombre : nombresSistemas.getOrDefault(idSistema, nombre), permiso, null));
                }
                JsonNode grupos = root.path("gruposCorreoDeshabilitados");
                if (grupos.isArray()) for (JsonNode grupo : grupos) {
                    if (!grupo.path("idGrupoCorreo").canConvertToInt()) continue;
                    cambiosGruposCorreo.add(new CambioGrupoCorreoHistorialDto(grupo.path("idGrupoCorreo").asInt(),
                            grupo.path("nombre").asText(""), grupo.path("correo").asText(""), "Habilitado", "Deshabilitado"));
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
                JsonNode cambiosPerfil = root.path("perfiles");
                if (cambiosPerfil.isArray()) {
                    for (JsonNode cambio : cambiosPerfil) {
                        Integer idSistema = cambio.path("idSistema").canConvertToInt()
                                ? cambio.path("idSistema").asInt() : null;
                        List<String> anteriores = listaTextos(cambio.path("perfilesAnteriores"));
                        List<String> nuevos = listaTextos(cambio.path("perfilesNuevos"));
                        List<String> agregados = nuevos.stream().filter(perfil -> !anteriores.contains(perfil)).toList();
                        List<String> eliminados = anteriores.stream().filter(perfil -> !nuevos.contains(perfil)).toList();
                        perfiles.add(new CambioPerfilesHistorialDto(idSistema,
                                idSistema == null ? null : nombresSistemas.get(idSistema), agregados, eliminados));
                    }
                }
                JsonNode cambiosPermisos = root.path("permisosCarpeta");
                if (cambiosPermisos.isArray()) {
                    for (JsonNode cambio : cambiosPermisos) {
                        Integer idSistema = cambio.path("idSistema").canConvertToInt()
                                ? cambio.path("idSistema").asInt() : null;
                        permisosCarpeta.add(new CambioPermisoCarpetaHistorialDto(
                                cambio.path("idAcceso").canConvertToInt() ? cambio.path("idAcceso").asInt() : null,
                                idSistema,
                                idSistema == null ? cambio.path("nombreSistema").asText(null) : nombresSistemas.get(idSistema),
                                cambio.path("permisoAnterior").asText(null),
                                cambio.path("permisoNuevo").asText(null)));
                    }
                }
                JsonNode cambiosGrupos = root.path("gruposCorreo");
                if (cambiosGrupos.isArray()) {
                    for (JsonNode cambio : cambiosGrupos) {
                        if (!cambio.path("idGrupoCorreo").canConvertToInt()) continue;
                        cambiosGruposCorreo.add(new CambioGrupoCorreoHistorialDto(
                                cambio.path("idGrupoCorreo").asInt(), cambio.path("nombre").asText(""),
                                cambio.path("correo").asText(""), cambio.path("estadoAnterior").asText(""),
                                cambio.path("estadoNuevo").asText("")));
                    }
                }
            }
            return new EventoHistorialAccesoDto(raw.idAuditoria(), raw.fecha(),
                    raw.idFuncionarioTecnico(), raw.funcionarioTecnico(),
                    aprobacion ? "APROBACION_SOLICITUD" : deshabilitacion ? "DESHABILITACION" : "EDICION_DIRECTA", raw.accion(),
                    raw.codigoSolicitud(), raw.tipoSolicitud(), cambios, perfiles, permisosCarpeta,
                    sistemasAprobados, gruposCorreo, cambiosGruposCorreo);
        } catch (JsonProcessingException exception) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "No se pudo leer un registro del historial de accesos.", exception);
        }
    }

    private static List<String> listaTextos(JsonNode nodo) {
        if (!nodo.isArray()) return List.of();
        return java.util.stream.StreamSupport.stream(nodo.spliterator(), false)
                .map(JsonNode::asText).toList();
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

    private static AccesosFuncionarioDto agrupar(Integer funcionarioId, List<SistemaAccesoRow> sistemas,
                                                  List<GrupoCorreoFuncionarioDto> gruposCorreo) {
        Map<String, List<SistemaAccesoRow>> porGrupo = new LinkedHashMap<>();
        sistemas.forEach(sistema -> porGrupo.computeIfAbsent(sistema.grupo(), ignored -> new ArrayList<>()).add(sistema));
        List<GrupoSistemaDto> grupos = porGrupo.entrySet().stream()
                .sorted(Comparator.comparingInt(entry -> ORDEN_GRUPOS.getOrDefault(entry.getKey(), Integer.MAX_VALUE)))
                .map(entry -> {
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
        return new AccesosFuncionarioDto(funcionarioId, grupos, gruposCorreo);
    }

    private static SistemaDto aSistema(SistemaAccesoRow sistema) {
        return new SistemaDto(sistema.idAcceso(), sistema.idSistema(), sistema.codigoCatalogo(), sistema.nombreSistema(),
                sistema.descripcion(), sistema.estadoSistema(), sistema.estadoAcceso(),
                perfilesDeSistema(sistema), sistema.permisoCarpeta(), sistema.esCarpetaCompartida());
    }

    private static List<String> perfilesDeSistema(SistemaAccesoRow sistema) {
        if (!Objects.equals(PLATAFORMAS_PERFILES.get(sistema.idSistema()), sistema.codigoCatalogo())) return List.of();
        return parsearPerfiles(sistema.observaciones());
    }

    private static boolean esPlataformaConPerfiles(SistemaAccesoRow sistema) {
        return sistema != null && Objects.equals(PLATAFORMAS_PERFILES.get(sistema.idSistema()), sistema.codigoCatalogo());
    }

    private static List<String> parsearPerfiles(String observaciones) {
        if (observaciones == null || observaciones.isBlank()) return List.of();
        if (!observaciones.startsWith(PREFIJO_PERFILES)) return List.of();
        return java.util.Arrays.stream(observaciones.substring(PREFIJO_PERFILES.length()).split(";"))
                .map(String::trim).filter(perfil -> !perfil.isBlank()).toList();
    }

    private static boolean permisoCarpetaValido(String permiso) {
        return "LECTURA".equals(permiso) || "LECTURA Y ESCRITURA".equals(permiso);
    }

    private static void validarPerfilesCatalogo(List<String> perfiles, List<String> permitidos, String tipo) {
        if (perfiles == null || perfiles.stream().anyMatch(perfil -> !permitidos.contains(perfil))
                || new HashSet<>(perfiles).size() != perfiles.size()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Hay perfiles " + tipo + " que no coinciden con el catálogo definido; no se modificó la información.");
        }
    }

    private static List<String> normalizarPerfiles(List<String> perfiles, List<String> ordenCatalogo) {
        Set<String> seleccionados = new HashSet<>(perfiles);
        return ordenCatalogo.stream().filter(seleccionados::contains).toList();
    }
}
