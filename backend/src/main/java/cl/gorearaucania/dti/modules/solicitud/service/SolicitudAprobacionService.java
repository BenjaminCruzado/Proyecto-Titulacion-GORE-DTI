package cl.gorearaucania.dti.modules.solicitud.service;

import cl.gorearaucania.dti.modules.solicitud.dto.SolicitudAprobacionResponse;
import cl.gorearaucania.dti.modules.acceso.service.PlataformaPerfilCatalogo;
import cl.gorearaucania.dti.modules.solicitud.repository.SolicitudAprobacionRepository;
import cl.gorearaucania.dti.modules.solicitud.repository.SolicitudAprobacionRepository.FuncionarioNuevo;
import cl.gorearaucania.dti.modules.solicitud.repository.SolicitudAprobacionRepository.GrupoCorreoRow;
import cl.gorearaucania.dti.modules.solicitud.repository.SolicitudAprobacionRepository.SistemaRow;
import cl.gorearaucania.dti.modules.solicitud.repository.SolicitudFichaRepository;
import cl.gorearaucania.dti.modules.solicitud.repository.SolicitudFichaRepository.SolicitudProcesoRow;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import cl.gorearaucania.dti.security.ActorActual;

@Service
public class SolicitudAprobacionService {
    private static final Pattern EMAIL = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    private static final Set<String> VINCULOS = Set.of("PLANTA", "CONTRATA", "HONORARIOS", "PRACTICANTE", "OTRO");
    private static final Set<String> DECISIONES = Set.of("HABILITAR", "NO_HABILITAR", "PENDIENTE");
    private static final Set<String> PERMISOS = Set.of("LECTURA", "LECTURA Y ESCRITURA");

    private final SolicitudFichaRepository solicitudes;
    private final SolicitudAprobacionRepository repository;
    private final ObjectMapper mapper;

    public SolicitudAprobacionService(SolicitudFichaRepository solicitudes,
            SolicitudAprobacionRepository repository, ObjectMapper mapper) {
        this.solicitudes = solicitudes;
        this.repository = repository;
        this.mapper = mapper;
    }

    @Transactional
    public SolicitudAprobacionResponse aprobar(Integer id) {
        try {
            return aprobarBloqueado(id);
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "El RUT, correo institucional o relación ya existe. No se aplicaron cambios.", exception);
        }
    }

    private SolicitudAprobacionResponse aprobarBloqueado(Integer id) {
        if (id == null || id < 1) throw error(HttpStatus.BAD_REQUEST, "El ID de solicitud debe ser positivo.");
        SolicitudProcesoRow solicitud = solicitudes.bloquearParaProceso(id).orElseThrow(() ->
                error(HttpStatus.NOT_FOUND, "No existe la solicitud indicada."));
        if (!"Habilitacion".equals(solicitud.tipoSolicitud())) {
            throw error(HttpStatus.CONFLICT, "Solo se pueden aprobar solicitudes de Habilitación.");
        }
        if (!("Pendiente".equals(solicitud.estadoSolicitud()) || "En Proceso".equals(solicitud.estadoSolicitud()))) {
            throw error(HttpStatus.CONFLICT, "La solicitud ya está procesada o rechazada.");
        }
        if (solicitud.datosJsonPreparacion() == null || solicitud.datosJsonPreparacion().isBlank()) {
            throw error(HttpStatus.CONFLICT, "Guarda el progreso de preparación antes de aprobar.");
        }

        JsonNode original;
        JsonNode progreso;
        try {
            original = mapper.readTree(solicitud.datosJsonRecibidos());
            progreso = mapper.readTree(solicitud.datosJsonPreparacion());
        } catch (JacksonException exception) {
            throw error(HttpStatus.INTERNAL_SERVER_ERROR, "No se pudo leer la solicitud o su preparación guardada.");
        }
        int schemaVersion = progreso == null ? -1 : progreso.path("schemaVersion").asInt(-1);
        if (progreso == null || !progreso.isObject() || (schemaVersion != 1 && schemaVersion != 2)) {
            throw error(HttpStatus.CONFLICT, "La preparación no tiene una versión compatible. Vuelve a guardar el progreso.");
        }

        FuncionarioNuevo funcionario = validarFuncionario(original, progreso);
        ValidacionRecursos recursos = validarRecursos(original, progreso);
        Integer responsable = ActorActual.idFuncionario();

        Integer funcionarioId = repository.crearFuncionario(funcionario);
        for (AccesoPreparado acceso : recursos.accesos().values()) {
            repository.crearAcceso(funcionarioId, acceso.idSistema(), responsable,
                    acceso.observaciones(), acceso.permiso());
        }
        for (Integer grupoId : recursos.grupos()) repository.crearRelacionGrupo(funcionarioId, grupoId);

        String resumen;
        try {
            List<Map<String, Object>> accesosAuditoria = recursos.accesos().values().stream().map(acceso -> {
                Map<String, Object> registro = new LinkedHashMap<>();
                registro.put("idSistema", acceso.idSistema());
                registro.put("codigoCatalogo", acceso.codigo());
                registro.put("nombreSistema", acceso.nombre());
                registro.put("permisoCarpeta", acceso.permiso());
                registro.put("observaciones", acceso.observaciones());
                return registro;
            }).toList();
            List<Map<String, Object>> carpetasEvaluadas = recursos.carpetasEvaluadas().stream().map(carpeta -> {
                Map<String, Object> registro = new LinkedHashMap<>();
                registro.put("claveOrigen", carpeta.claveOrigen());
                registro.put("codigoCatalogo", carpeta.codigo());
                registro.put("nombreSistema", carpeta.nombre());
                registro.put("permisoOriginal", carpeta.permisoOriginal());
                registro.put("permisoSeleccionado", carpeta.permisoSeleccionado());
                registro.put("decision", carpeta.decision());
                registro.put("permisoAplicado", carpeta.permisoAplicado());
                registro.put("permisoModificado", carpeta.permisoOriginal() != null
                        && carpeta.permisoSeleccionado() != null
                        && !carpeta.permisoOriginal().equals(carpeta.permisoSeleccionado()));
                return registro;
            }).toList();
            Map<String, Object> funcionarioSnapshot = new LinkedHashMap<>();
            funcionarioSnapshot.put("rut", funcionario.rut());
            funcionarioSnapshot.put("primerNombre", funcionario.primerNombre());
            funcionarioSnapshot.put("segundoNombre", funcionario.segundoNombre());
            funcionarioSnapshot.put("primerApellido", funcionario.primerApellido());
            funcionarioSnapshot.put("segundoApellido", funcionario.segundoApellido());
            funcionarioSnapshot.put("telefonoPersonal", funcionario.telefonoPersonal());
            funcionarioSnapshot.put("correoPersonal", funcionario.correoPersonal());
            funcionarioSnapshot.put("correoInstitucional", funcionario.correoInstitucional());
            funcionarioSnapshot.put("fechaIngreso", funcionario.fechaIngreso() == null
                    ? null : funcionario.fechaIngreso().toString());
            funcionarioSnapshot.put("calidadJuridica", funcionario.vinculo());
            funcionarioSnapshot.put("cargo", funcionario.cargo());
            funcionarioSnapshot.put("pisoUbicacion", funcionario.pisoUbicacion());
            funcionarioSnapshot.put("codigoMethasys", funcionario.codigoMethasys());
            funcionarioSnapshot.put("idUnidadOrg", funcionario.idUnidad());
            funcionarioSnapshot.put("unidad", repository.buscarUnidadSnapshot(funcionario.idUnidad()));
            funcionarioSnapshot.put("idJefeDirecto", funcionario.idJefeDirecto());
            funcionarioSnapshot.put("jefeDirecto", funcionario.idJefeDirecto() == null
                    ? null : repository.buscarFuncionarioSnapshot(funcionario.idJefeDirecto()));
            funcionarioSnapshot.put("trazabilidad", progreso.path("usuario").path("trazabilidad"));
            Map<String, Object> resumenAprobacion = new LinkedHashMap<>();
            resumenAprobacion.put("snapshotVersion", 2);
            resumenAprobacion.put("codigoSolicitud", solicitud.codigoSolicitud());
            resumenAprobacion.put("rutFuncionario", funcionario.rut());
            resumenAprobacion.put("funcionario", funcionarioSnapshot);
            resumenAprobacion.put("accesos", accesosAuditoria);
            resumenAprobacion.put("carpetasEvaluadas", carpetasEvaluadas);
            resumenAprobacion.put("gruposCorreo", repository.buscarGruposCorreoPorIds(recursos.grupos()).stream().map(grupo -> {
                Map<String, Object> registro = new LinkedHashMap<>();
                registro.put("idGrupoCorreo", grupo.id());
                registro.put("nombre", grupo.nombre());
                registro.put("correo", grupo.correo());
                return registro;
            }).toList());
            if (recursos.idFuncionarioReferenciaMethasys() != null) {
                resumenAprobacion.put("methasysEvaluado", Map.of(
                        "idFuncionarioReferencia", recursos.idFuncionarioReferenciaMethasys(),
                        "perfilesVigentes", recursos.perfilesMethasysEvaluados().stream().map(s -> Map.of(
                                "idSistema", s.id(), "codigoCatalogo", s.codigo(), "nombreSistema", s.nombre(),
                                "subgrupo", s.subgrupo() == null ? "" : s.subgrupo())).toList()));
            }
            if (recursos.decisionGlobalMethasys() != null) {
                resumenAprobacion.put("decisionGlobalMethasys", recursos.decisionGlobalMethasys());
            }
            resumen = mapper.writeValueAsString(resumenAprobacion);
        } catch (JacksonException exception) {
            throw error(HttpStatus.INTERNAL_SERVER_ERROR, "No se pudo preparar la auditoría de aprobación.");
        }
        var auditoria = repository.crearAuditoria(id, funcionarioId, responsable, resumen);
        if (solicitudes.marcarProcesada(id) != 1) {
            throw error(HttpStatus.CONFLICT, "No se pudo actualizar el estado de la solicitud.");
        }
        return new SolicitudAprobacionResponse(id, solicitud.codigoSolicitud(), "Procesada",
                funcionarioId, auditoria.id(), auditoria.fecha());
    }

    private FuncionarioNuevo validarFuncionario(JsonNode original, JsonNode progreso) {
        JsonNode usuario = progreso.path("usuario");
        String rut = normalizarRut(texto(usuario.path("rut")));
        if (rut == null || !rutValido(rut)) throw error(HttpStatus.BAD_REQUEST,
                "El RUT preparado no tiene un formato válido o su dígito verificador no coincide.");
        if (repository.contarPorRut(rut) > 0) throw error(HttpStatus.CONFLICT,
                "El RUT ya existe en funcionarios. La solicitud de Habilitación no puede aprobarse.");

        String primerNombre = requerido(usuario, "primerNombre", 50, "Primer nombre");
        String segundoNombre = opcional(usuario, "segundoNombre", 50, "Segundo nombre");
        String primerApellido = requerido(usuario, "primerApellido", 50, "Primer apellido");
        String segundoApellido = opcional(usuario, "segundoApellido", 50, "Segundo apellido");
        String telefono = opcional(usuario, "telefonoPersonal", 20, "Teléfono personal");
        String correoPersonal = opcional(usuario, "correoPersonal", 100, "Correo personal");
        String correoInstitucional = requerido(usuario, "correoInstitucional", 100, "Correo institucional");
        if (!EMAIL.matcher(correoInstitucional).matches()) throw error(HttpStatus.BAD_REQUEST,
                "El correo institucional no tiene un formato válido.");
        if (repository.contarPorCorreoInstitucional(correoInstitucional) > 0) throw error(HttpStatus.CONFLICT,
                "El correo institucional ya está asociado a otro funcionario.");
        String cargo = requerido(usuario, "cargo", 100, "Cargo");
        String pisoUbicacion = opcionalPiso(usuario, "pisoUbicacion", "Piso/ubicación");
        Integer codigoMethasys = opcionalEntero(usuario, "codigoMethasys", "Código Methasys");
        String vinculo = requerido(usuario, "calidadJuridica", 20, "Calidad jurídica").toUpperCase(Locale.ROOT);
        if (!VINCULOS.contains(vinculo)) throw error(HttpStatus.BAD_REQUEST,
                "La calidad jurídica debe ser PLANTA, CONTRATA, HONORARIOS, PRACTICANTE u OTRO.");
        String fechaTexto = opcional(usuario, "fechaIngreso", 10, "Fecha de ingreso de solicitud");
        LocalDate fecha = null;
        if (fechaTexto != null && !fechaTexto.isBlank()) {
            try { fecha = LocalDate.parse(fechaTexto); }
            catch (DateTimeParseException exception) { throw error(HttpStatus.BAD_REQUEST, "La fecha de ingreso de solicitud debe usar el formato AAAA-MM-DD."); }
        }

        int unidad = usuario.path("idUnidadOrg").asInt(0);
        if (unidad < 1 || repository.contarUnidad(unidad) != 1) throw error(HttpStatus.BAD_REQUEST,
                "La unidad organizacional seleccionada no existe.");
        Integer jefe = usuario.path("idJefeDirecto").isNumber() ? usuario.path("idJefeDirecto").asInt() : null;
        if (jefe != null && repository.contarFuncionario(jefe) != 1) throw error(HttpStatus.BAD_REQUEST,
                "El jefe directo seleccionado ya no existe.");

        return new FuncionarioNuevo(unidad, jefe, rut, primerNombre, segundoNombre, primerApellido,
                segundoApellido, telefono, correoPersonal, correoInstitucional, cargo, vinculo, fecha,
                pisoUbicacion, codigoMethasys);
    }

    private ValidacionRecursos validarRecursos(JsonNode original, JsonNode progreso) {
        Map<String, SistemaRow> catalogo = new LinkedHashMap<>();
        List<EntradaAcceso> entradas = new ArrayList<>();
        agregarEntradas(original, progreso, "accesos", "accesos", entradas);
        agregarEntradas(original, progreso, "intranets", "intranets", entradas);
        agregarEntradas(original, progreso, "carpetas", "carpetas", entradas);
        agregarEntradas(original, progreso, "plataformas", "plataformas", entradas);
        agregarAccesosDirectos(original, progreso, entradas);

        JsonNode methasysOriginal = progreso.path("methasys");
        Integer referenciaMethasys = null;
        String decisionGlobalMethasys = null;
        List<SistemaRow> perfilesMethasysEvaluados = List.of();
        if (solicitaMethasys(original.path("methasysSolicitado"))) {
            if (progreso.path("schemaVersion").asInt(1) == 1) {
                if (!methasysOriginal.isArray()) throw error(HttpStatus.BAD_REQUEST,
                        "Falta la preparación de los perfiles Methasys solicitados.");
                for (JsonNode item : methasysOriginal) {
                    String codigo = texto(item.path("codigo"));
                    String decision = decision(item.path("decision"), "Methasys " + codigo);
                    if (codigo.isBlank()) throw error(HttpStatus.BAD_REQUEST, "Hay un perfil Methasys sin código de catálogo.");
                    entradas.add(new EntradaAcceso("methasys", "methasys:" + codigo, codigo, decision,
                            "", "", item.path("idSistema").asInt(0), ""));
                }
                if (methasysOriginal.isEmpty()) throw error(HttpStatus.BAD_REQUEST,
                        "Methasys está solicitado, pero no hay perfiles del catálogo preparados.");
            } else {
                JsonNode seleccion = progreso.path("methasysSeleccion");
                String decisionGlobalTexto = texto(seleccion.path("decisionGlobal"));
                if (!decisionGlobalTexto.isBlank() && !Set.of("HABILITAR", "NO_HABILITAR").contains(decisionGlobalTexto))
                    throw error(HttpStatus.BAD_REQUEST, "La decisión global de Methasys no es válida.");
                decisionGlobalMethasys = decisionGlobalTexto.isBlank() ? null : decisionGlobalTexto;
                referenciaMethasys = seleccion.path("idFuncionarioReferencia").isIntegralNumber()
                        ? seleccion.path("idFuncionarioReferencia").asInt() : null;
                JsonNode perfiles = seleccion.path("perfiles");
                if (!perfiles.isArray()) throw error(HttpStatus.CONFLICT, "Falta el conjunto de perfiles Methasys preparado.");
                Map<Integer, JsonNode> porId = new LinkedHashMap<>();
                for (JsonNode item : perfiles) {
                    int idSistema = item.path("idSistema").asInt(0);
                    if (idSistema < 1 || porId.putIfAbsent(idSistema, item) != null)
                        throw error(HttpStatus.CONFLICT, "La preparación contiene perfiles Methasys duplicados o sin identificador.");
                }
                if (referenciaMethasys == null) {
                    if (!porId.isEmpty() || !"NO_HABILITAR".equals(decisionGlobalMethasys)
                            || !"SIN_SELECCION".equals(texto(seleccion.path("estadoConsulta"))))
                        throw error(HttpStatus.CONFLICT, "Sin funcionario de referencia solo se puede rechazar la sección Methasys.");
                } else {
                    if (repository.contarFuncionario(referenciaMethasys) != 1)
                        throw error(HttpStatus.CONFLICT, "El funcionario de referencia ya no existe.");
                    String estadoConsulta = texto(seleccion.path("estadoConsulta"));
                    if (!"COMPLETA".equals(estadoConsulta) && !"SIN_PERFILES".equals(estadoConsulta))
                        throw error(HttpStatus.CONFLICT, "La consulta Methasys no terminó correctamente. Vuelve a consultar y guardar.");
                    perfilesMethasysEvaluados = repository.buscarMethasysHabilitados(referenciaMethasys);
                    if ((perfilesMethasysEvaluados.isEmpty() && !"SIN_PERFILES".equals(estadoConsulta))
                            || (!perfilesMethasysEvaluados.isEmpty() && !"COMPLETA".equals(estadoConsulta)))
                        throw error(HttpStatus.CONFLICT, "El estado de consulta Methasys no coincide con los perfiles vigentes.");
                }
                Map<Integer, SistemaRow> vigentes = new LinkedHashMap<>();
                perfilesMethasysEvaluados.forEach(s -> vigentes.put(s.id(), s));
                if (!porId.keySet().equals(vigentes.keySet()))
                    throw error(HttpStatus.CONFLICT, "Los perfiles Methasys habilitados del funcionario cambiaron desde la consulta. Actualiza la preparación antes de aprobar.");
                if (referenciaMethasys != null && porId.isEmpty() && decisionGlobalMethasys == null)
                    throw error(HttpStatus.BAD_REQUEST, "Decide si rechazar o aprobar la sección Methasys sin perfiles asignados.");
                for (SistemaRow actual : perfilesMethasysEvaluados) {
                    JsonNode item = porId.get(actual.id());
                    if (!actual.codigo().equals(texto(item.path("codigo"))))
                        throw error(HttpStatus.CONFLICT, "El identificador de un perfil Methasys no coincide con su código actual.");
                    String decision = decision(item.path("decision"), "Methasys " + actual.codigo());
                    entradas.add(new EntradaAcceso("methasys", "methasys:" + actual.id(), actual.codigo(), decision,
                            "", "", actual.id(), ""));
                }
            }
        } else if ((methasysOriginal.isArray() && !methasysOriginal.isEmpty())
                || (progreso.path("methasysSeleccion").path("perfiles").isArray()
                    && !progreso.path("methasysSeleccion").path("perfiles").isEmpty())) {
            throw error(HttpStatus.BAD_REQUEST, "La preparación contiene perfiles Methasys aunque Janis no los solicitó.");
        }

        JsonNode perfilesMethasysDirectos = progreso.path("methasysDirectos");
        Map<Integer, String> decisionesDirectas = new LinkedHashMap<>();
        if (!perfilesMethasysDirectos.isMissingNode() && !perfilesMethasysDirectos.isNull()) {
            if (!perfilesMethasysDirectos.isArray()) throw error(HttpStatus.BAD_REQUEST,
                    "Los perfiles Methasys directos deben ser una lista.");
            Set<Integer> idsDirectos = new LinkedHashSet<>();
            for (JsonNode item : perfilesMethasysDirectos) {
                int idSistema = item.path("idSistema").asInt(0);
                String codigo = texto(item.path("codigo"));
                if (idSistema < 1 || codigo.isBlank() || !idsDirectos.add(idSistema)) throw error(
                        HttpStatus.BAD_REQUEST, "La preparación contiene un perfil Methasys directo incompleto o duplicado.");
                if (entradas.stream().anyMatch(e -> "methasys".equals(e.fuente()) && idSistema == (e.idSistema() == null ? 0 : e.idSistema())))
                    throw error(HttpStatus.CONFLICT, "Un perfil Methasys no puede repetirse entre la solicitud y las asignaciones directas.");
                String decision = decision(item.path("decision"), "perfil Methasys directo " + codigo);
                decisionesDirectas.put(idSistema, decision);
                if ("PENDIENTE".equals(decision)) continue;
                entradas.add(new EntradaAcceso("methasys", "direct:methasys:" + idSistema, codigo,
                        decision, "", "", idSistema, ""));
            }
        }
        JsonNode seleccionMethasysDirecta = progreso.path("methasysSeleccion");
        JsonNode referenciaMethasysDirecta = seleccionMethasysDirecta.path("idFuncionarioReferencia");
        boolean habilitacionMethasysDirecta = !solicitaMethasys(original.path("methasysSolicitado"))
                && seleccionMethasysDirecta.path("habilitacionDirecta").asBoolean(false);
        if (habilitacionMethasysDirecta && !referenciaMethasysDirecta.isIntegralNumber()
                && !decisionesDirectas.containsValue("HABILITAR")) throw error(HttpStatus.BAD_REQUEST,
                "Methasys fue habilitado, pero debes aprobar al menos un perfil del catálogo.");
        if (habilitacionMethasysDirecta && referenciaMethasysDirecta.isIntegralNumber()) {
            int idFuncionarioReferencia = referenciaMethasysDirecta.asInt();
            if (repository.contarFuncionario(idFuncionarioReferencia) != 1) throw error(HttpStatus.CONFLICT,
                    "El funcionario de referencia Methasys ya no existe.");
            List<SistemaRow> perfilesReferencia = repository.buscarMethasysHabilitados(idFuncionarioReferencia);
            String estadoConsulta = texto(seleccionMethasysDirecta.path("estadoConsulta"));
            if ((perfilesReferencia.isEmpty() && !"SIN_PERFILES".equals(estadoConsulta))
                    || (!perfilesReferencia.isEmpty() && !"COMPLETA".equals(estadoConsulta))) throw error(
                    HttpStatus.CONFLICT, "El estado de consulta Methasys no coincide con los perfiles vigentes.");
            for (SistemaRow perfil : perfilesReferencia) {
                String decisionPerfil = decisionesDirectas.get(perfil.id());
                if (!"HABILITAR".equals(decisionPerfil) && !"NO_HABILITAR".equals(decisionPerfil)) throw error(
                        HttpStatus.BAD_REQUEST, "Decide aprobar o rechazar todos los perfiles Methasys del funcionario de referencia.");
            }
            if (perfilesReferencia.isEmpty() && !decisionesDirectas.containsValue("HABILITAR")) throw error(
                    HttpStatus.BAD_REQUEST, "Methasys fue habilitado, pero debes aprobar al menos un perfil del catálogo.");
        }

        LinkedHashSet<String> codigos = new LinkedHashSet<>();
        entradas.forEach(e -> codigos.add(e.codigo()));
        for (SistemaRow sistema : repository.buscarSistemas(List.copyOf(codigos))) catalogo.put(sistema.codigo(), sistema);
        if (solicitaMethasys(original.path("methasysSolicitado")) && progreso.path("schemaVersion").asInt(1) == 1) {
            Set<String> preparadosMethasys = new LinkedHashSet<>();
            entradas.stream().filter(e -> "methasys".equals(e.fuente())).forEach(e -> preparadosMethasys.add(e.codigo()));
            Set<String> catalogoMethasys = repository.listarMethasys().stream()
                    .map(SistemaRow::codigo).collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
            if (!preparadosMethasys.equals(catalogoMethasys)) throw error(HttpStatus.CONFLICT,
                    "Los perfiles Methasys guardados ya no coinciden con el catálogo actual. Vuelve a abrir y guardar el progreso.");
        }
        Map<Integer, AccesoPreparado> accesos = new LinkedHashMap<>();
        Map<Integer, Set<String>> decisionesNoPerfil = new LinkedHashMap<>();
        List<CarpetaEvaluada> carpetasEvaluadas = new ArrayList<>();
        for (EntradaAcceso entrada : entradas) {
            SistemaRow sistema = catalogo.get(entrada.codigo());
            if (sistema == null) throw error(HttpStatus.CONFLICT,
                    "El código de catálogo " + entrada.codigo() + " no existe en sistema_institucional.");
            if (entrada.idSistema() == null || entrada.idSistema() < 1) throw error(HttpStatus.CONFLICT,
                    "El código " + entrada.codigo() + " no tiene una coincidencia confirmada en la preparación guardada.");
            if (!entrada.idSistema().equals(sistema.id())) throw error(HttpStatus.CONFLICT,
                    "El código " + entrada.codigo() + " no coincide con el ID de catálogo guardado en la preparación.");
            if ("methasys".equals(entrada.fuente()) && !"methasys".equalsIgnoreCase(sistema.grupo().trim())) {
                throw error(HttpStatus.CONFLICT, "El perfil " + entrada.codigo() + " no pertenece al grupo Methasys.");
            }
            if ("plataformas".equals(entrada.fuente()) && entrada.claveOrigen().startsWith("direct:")
                    && !entrada.perfil().isBlank()
                    && !"Otras plataformas institucionales".equals(sistema.grupo().trim())) {
                throw error(HttpStatus.CONFLICT,
                        "Los perfiles adicionales solo se permiten en Otras plataformas institucionales.");
            }
            if ("PENDIENTE".equals(entrada.decision())) throw error(HttpStatus.BAD_REQUEST,
                    "Hay una decisión pendiente para " + entrada.codigo() + ".");
            boolean plataformaSinPerfiles = "plataformas".equals(entrada.fuente())
                    && ("APP-007".equals(sistema.codigo())
                        || (PlataformaPerfilCatalogo.perfiles(sistema.codigo()) == null
                            && entrada.perfil().isBlank()));
            if (!"plataformas".equals(entrada.fuente()) || plataformaSinPerfiles) {
                decisionesNoPerfil.computeIfAbsent(sistema.id(), ignored -> new LinkedHashSet<>()).add(entrada.decision());
            }
            AccesoPreparado actual = accesos.computeIfAbsent(sistema.id(),
                    ignored -> new AccesoPreparado(sistema.id(), sistema.codigo(), sistema.nombre()));
            boolean habilitar = "HABILITAR".equals(entrada.decision());
            if ("plataformas".equals(entrada.fuente()) && !plataformaSinPerfiles) {
                List<String> perfiles = PlataformaPerfilCatalogo.buscarCanonicos(sistema.codigo(), entrada.perfil())
                        .orElseThrow(() -> error(HttpStatus.CONFLICT,
                                "Perfil no reconocido para la plataforma " + sistema.codigo() + " ("
                                        + sistema.nombre() + "): \"" + entrada.perfil()
                                        + "\". No se aprobó la solicitud; corrige el perfil y vuelve a procesarla."));
                if (habilitar) actual.perfiles.addAll(perfiles);
            }
            String permiso = null;
            if ("carpetas".equals(entrada.fuente())) {
                if (habilitar && !PERMISOS.contains(entrada.permisoPreparado())) throw error(HttpStatus.BAD_REQUEST,
                        "La carpeta " + entrada.codigo() + " debe tener un permiso final LECTURA o LECTURA Y ESCRITURA.");
                permiso = habilitar ? entrada.permisoPreparado() : null;
                carpetasEvaluadas.add(new CarpetaEvaluada(entrada.claveOrigen(), sistema.codigo(), sistema.nombre(),
                        valorSnapshot(entrada.permisoOriginal()), valorSnapshot(entrada.permisoPreparado()),
                        entrada.decision(), permiso));
            }
            if (!habilitar) continue;
            if (!"Activo".equals(sistema.estado())) throw error(HttpStatus.CONFLICT,
                    "El sistema " + sistema.nombre() + " (" + sistema.codigo() + ") está inactivo.");
            actual.habilitar = true;
            if (permiso != null && actual.permiso != null && !actual.permiso.equals(permiso)) {
                throw error(HttpStatus.CONFLICT, "Hay permisos de carpeta contradictorios para " + sistema.codigo() + ".");
            }
            if (permiso != null) actual.permiso = permiso;
        }
        for (Map.Entry<Integer, Set<String>> decision : decisionesNoPerfil.entrySet()) {
            if (decision.getValue().contains("HABILITAR") && decision.getValue().contains("NO_HABILITAR")) {
                throw error(HttpStatus.CONFLICT, "Hay decisiones contradictorias para el sistema ID " + decision.getKey() + ".");
            }
        }
        accesos.values().removeIf(a -> !a.habilitar);
        accesos.values().forEach(a -> {
            if (!a.perfiles.isEmpty()) {
                a.observaciones = "Perfiles habilitados: " + String.join("; ", a.perfiles);
            }
        });

        List<GrupoCorreoRow> grupos = new ArrayList<>(validarGrupos(original, progreso));
        grupos.addAll(validarGruposDirectos(original, progreso));
        List<Integer> gruposAprobados = grupos.stream().map(GrupoCorreoRow::id).toList();
        return new ValidacionRecursos(accesos, gruposAprobados, carpetasEvaluadas,
                referenciaMethasys, perfilesMethasysEvaluados, decisionGlobalMethasys);
    }

    private void agregarAccesosDirectos(JsonNode original, JsonNode progreso, List<EntradaAcceso> destino) {
        JsonNode directos = progreso.path("accesosDirectos");
        if (directos.isMissingNode() || directos.isNull()) return;
        if (!directos.isArray()) throw error(HttpStatus.BAD_REQUEST, "Las asignaciones directas deben ser una lista.");
        Set<String> solicitados = new LinkedHashSet<>();
        Map<String, Set<String>> perfilesSolicitados = new LinkedHashMap<>();
        for (String fuente : List.of("accesos", "intranets", "plataformas", "carpetas")) {
            JsonNode items = original.path(fuente);
            if (items.isArray()) for (JsonNode item : items) {
                String codigo = texto(item.path("codigo"));
                if (!codigo.isBlank()) {
                    solicitados.add(fuente + ":" + codigo);
                    if ("plataformas".equals(fuente) && !texto(item.path("perfil")).isBlank()) {
                        perfilesSolicitados.computeIfAbsent(codigo, ignored -> new LinkedHashSet<>())
                                .addAll(clavesPerfiles(codigo, texto(item.path("perfil"))));
                    }
                }
            }
        }
        Set<String> identidades = new LinkedHashSet<>();
        for (JsonNode item : directos) {
            String fuente = texto(item.path("fuente"));
            String codigo = texto(item.path("codigo"));
            int idSistema = item.path("idSistema").asInt(0);
            String perfil = texto(item.path("perfil"));
            if (!Set.of("accesos", "intranets", "plataformas", "carpetas").contains(fuente)
                    || codigo.isBlank() || idSistema < 1) throw error(HttpStatus.BAD_REQUEST,
                    "Una asignación directa no tiene fuente, código o identificador de sistema válido.");
            boolean recursoSolicitado = solicitados.contains(fuente + ":" + codigo);
            String perfilCanonico = null;
            if ("plataformas".equals(fuente) && !perfil.isBlank()) {
                perfilCanonico = PlataformaPerfilCatalogo.buscarCanonicos(codigo, perfil)
                        .filter(perfiles -> perfiles.size() == 1).map(perfiles -> perfiles.get(0)).orElse(null);
            }
            if (recursoSolicitado) {
                boolean perfilAdicionalDeSolicitud = "plataformas".equals(fuente)
                        && perfilCanonico != null
                        && !perfilesSolicitados.getOrDefault(codigo, Set.of())
                                .contains(clavePerfil(codigo, perfilCanonico));
                if (!perfilAdicionalDeSolicitud) throw error(HttpStatus.CONFLICT,
                        "Un recurso o perfil solicitado no puede volver a registrarse como asignación directa.");
            }
            if ("plataformas".equals(fuente) && !perfil.isBlank() && perfilCanonico == null) throw error(
                    HttpStatus.CONFLICT, "El perfil adicional no pertenece al catálogo autorizado de " + codigo + ".");
            if (perfilCanonico != null) perfil = perfilCanonico;
            String identidadPerfil = perfil.isBlank() ? "" : clavePerfil(codigo, perfil);
            String identidad = fuente + ":" + idSistema + ":" + identidadPerfil;
            if (!identidades.add(identidad)) throw error(HttpStatus.BAD_REQUEST,
                    "La preparación contiene una asignación directa duplicada.");
            String decision = decision(item.path("decision"), "asignación directa " + codigo);
            if ("PENDIENTE".equals(decision)) continue;
            String permiso = texto(item.path("permisoPreparado"));
            destino.add(new EntradaAcceso(fuente, "direct:" + identidad, codigo, decision,
                    "", permiso, idSistema, perfil));
        }
    }

    private static String clavePerfil(String codigo, String perfil) {
        String canonico = PlataformaPerfilCatalogo.buscarCanonicos(codigo, perfil)
                .filter(perfiles -> perfiles.size() == 1).map(perfiles -> perfiles.get(0)).orElse(perfil);
        return normalizarPerfil(canonico);
    }

    private static Set<String> clavesPerfiles(String codigo, String perfil) {
        return PlataformaPerfilCatalogo.buscarCanonicos(codigo, perfil)
                .map(perfiles -> perfiles.stream().map(SolicitudAprobacionService::normalizarPerfil)
                        .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new)))
                .orElseGet(() -> new LinkedHashSet<>(Set.of(normalizarPerfil(perfil))));
    }

    private static String normalizarPerfil(String perfil) {
        String colapsado = perfil.trim().replaceAll("\\s+", " ");
        return Normalizer.normalize(colapsado, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT);
    }

    private List<GrupoCorreoRow> validarGruposDirectos(JsonNode original, JsonNode progreso) {
        JsonNode directos = progreso.path("gruposCorreoDirectos");
        if (directos.isMissingNode() || directos.isNull()) return List.of();
        if (!directos.isArray()) throw error(HttpStatus.BAD_REQUEST, "Los grupos directos deben ser una lista.");
        Set<String> solicitados = new LinkedHashSet<>();
        JsonNode originales = original.path("gruposCorreo");
        if (originales.isArray()) originales.forEach(item -> solicitados.add(
                texto(item.path("correo")).trim().toLowerCase(Locale.ROOT)));
        Set<Integer> ids = new LinkedHashSet<>();
        Set<String> correos = new LinkedHashSet<>();
        for (JsonNode item : directos) {
            int id = item.path("idGrupoCorreo").asInt(0);
            String correo = texto(item.path("correo")).trim().toLowerCase(Locale.ROOT);
            if (id < 1 || correo.isBlank() || !ids.add(id) || !correos.add(correo)) throw error(
                    HttpStatus.BAD_REQUEST, "Hay un grupo de correo directo incompleto o duplicado.");
            if (solicitados.contains(correo)) throw error(HttpStatus.CONFLICT,
                    "Un grupo de correo solicitado no puede volver a registrarse como asignación directa.");
        }
        Map<String, GrupoCorreoRow> catalogo = new LinkedHashMap<>();
        for (GrupoCorreoRow grupo : repository.buscarGruposCorreo(correos.stream().toList()))
            catalogo.put(grupo.correo().trim().toLowerCase(Locale.ROOT), grupo);
        List<GrupoCorreoRow> habilitados = new ArrayList<>();
        for (JsonNode item : directos) {
            String correo = texto(item.path("correo")).trim().toLowerCase(Locale.ROOT);
            GrupoCorreoRow grupo = catalogo.get(correo);
            if (grupo == null || grupo.id() != item.path("idGrupoCorreo").asInt(0)) throw error(
                    HttpStatus.CONFLICT, "El grupo directo ya no coincide con el catálogo actual.");
            String decision = decision(item.path("decision"), "grupo directo " + correo);
            if ("PENDIENTE".equals(decision)) continue;
            if ("HABILITAR".equals(decision)) habilitados.add(grupo);
        }
        return habilitados;
    }

    private void agregarEntradas(JsonNode original, JsonNode progreso, String nombre, String clave,
                                 List<EntradaAcceso> destino) {
        JsonNode solicitados = original.path(nombre);
        JsonNode preparados = progreso.path(clave);
        int cantidad = solicitados.isArray() ? solicitados.size() : 0;
        if (cantidad == 0) {
            if (preparados.isArray() && !preparados.isEmpty()) throw error(HttpStatus.BAD_REQUEST,
                    "La preparación incluye elementos de " + nombre + " que Janis no solicitó.");
            return;
        }
        if (!preparados.isArray()) throw error(HttpStatus.BAD_REQUEST, "Falta la preparación de " + nombre + ".");
        Map<String, JsonNode> porClave = new LinkedHashMap<>();
        for (JsonNode item : preparados) {
            String origen = texto(item.path("claveOrigen"));
            if (porClave.put(origen, item) != null) throw error(HttpStatus.BAD_REQUEST,
                    "La preparación de " + nombre + " contiene una referencia duplicada.");
        }
        for (int i = 0; i < cantidad; i++) {
            JsonNode originalItem = solicitados.get(i);
            String codigoOriginal = texto(originalItem.path("codigo"));
            String origen = nombre + ":" + i;
            JsonNode item = porClave.remove(origen);
            if (item == null || !codigoOriginal.equals(texto(item.path("codigo")))) throw error(HttpStatus.CONFLICT,
                    "La preparación de " + nombre + " no coincide con el JSON original en el elemento " + (i + 1) + ".");
            if (codigoOriginal.isBlank()) throw error(HttpStatus.BAD_REQUEST,
                    "El elemento " + (i + 1) + " de " + nombre + " no tiene código de catálogo.");
            String permisoOriginal = "carpetas".equals(nombre) ? texto(originalItem.path("permiso")) : "";
            String permisoSolicitado = "carpetas".equals(nombre) ? texto(item.path("permisoSolicitado")) : "";
            if ("carpetas".equals(nombre) && !permisoSolicitado.equals(permisoOriginal)) {
                throw error(HttpStatus.CONFLICT, "El permiso de la carpeta " + codigoOriginal
                        + " no coincide con el valor original recibido desde Janis.");
            }
            String decision = decision(item.path("decision"), nombre);
            String permisoPreparado = "";
            if ("carpetas".equals(nombre)) {
                JsonNode preparado = item.get("permisoPreparado");
                permisoPreparado = preparado == null || preparado.isNull()
                        ? permisoOriginal : texto(preparado);
                boolean permisoFinalExplicito = preparado != null && !preparado.isNull();
                if (permisoFinalExplicito && !permisoPreparado.isBlank() && !PERMISOS.contains(permisoPreparado)) {
                    throw error(HttpStatus.BAD_REQUEST, "El permiso final de la carpeta " + codigoOriginal
                            + " debe ser LECTURA o LECTURA Y ESCRITURA.");
                }
            }
            destino.add(new EntradaAcceso(nombre, origen, codigoOriginal, decision,
                    permisoOriginal, permisoPreparado, item.path("idSistema").asInt(0),
                    texto(originalItem.path("perfil"))));
        }
        if (!porClave.isEmpty()) throw error(HttpStatus.BAD_REQUEST,
                "La preparación contiene referencias de " + nombre + " que no están en la solicitud original.");
    }

    private List<GrupoCorreoRow> validarGrupos(JsonNode original, JsonNode progreso) {
        JsonNode solicitados = original.path("gruposCorreo");
        JsonNode preparados = progreso.path("gruposCorreo");
        if (!solicitados.isArray() || solicitados.isEmpty()) {
            if (preparados.isArray() && !preparados.isEmpty()) throw error(HttpStatus.BAD_REQUEST,
                    "La preparación incluye grupos de correo no solicitados.");
            return List.of();
        }
        if (!preparados.isArray()) throw error(HttpStatus.BAD_REQUEST, "Falta la preparación de grupos de correo.");
        Map<String, Set<String>> referencias = new LinkedHashMap<>();
        for (int i = 0; i < solicitados.size(); i++) {
            String correo = texto(solicitados.get(i).path("correo")).trim().toLowerCase(Locale.ROOT);
            if (correo.isBlank()) throw error(HttpStatus.BAD_REQUEST,
                    "El grupo de correo " + (i + 1) + " no incluye un correo válido.");
            referencias.computeIfAbsent(correo, ignored -> new LinkedHashSet<>()).add("gruposCorreo:" + i);
        }
        Map<String, GrupoCorreoRow> catalogo = new LinkedHashMap<>();
        for (GrupoCorreoRow grupo : repository.buscarGruposCorreo(referencias.keySet().stream().toList())) {
            catalogo.put(grupo.correo().trim().toLowerCase(Locale.ROOT), grupo);
        }
        Map<String, JsonNode> porCorreo = new LinkedHashMap<>();
        for (JsonNode item : preparados) {
            String correo = texto(item.path("correo")).trim().toLowerCase(Locale.ROOT);
            if (porCorreo.put(correo, item) != null) throw error(HttpStatus.BAD_REQUEST,
                    "La preparación contiene un correo duplicado en grupos de correo.");
        }
        List<GrupoCorreoRow> habilitados = new ArrayList<>();
        for (Map.Entry<String, Set<String>> esperado : referencias.entrySet()) {
            JsonNode item = porCorreo.remove(esperado.getKey());
            if (item == null) throw error(HttpStatus.CONFLICT,
                    "Falta la decisión para el grupo de correo " + esperado.getKey() + ".");
            Set<String> clavesGuardadas = new LinkedHashSet<>();
            JsonNode claves = item.path("clavesOrigen");
            if (claves.isArray()) claves.forEach(k -> clavesGuardadas.add(k.asText()));
            if (!clavesGuardadas.equals(esperado.getValue())) throw error(HttpStatus.CONFLICT,
                    "Las referencias del grupo de correo " + esperado.getKey() + " no coinciden con Janis.");
            String decision = decision(item.path("decision"), "grupo de correo " + esperado.getKey());
            if ("PENDIENTE".equals(decision)) throw error(HttpStatus.BAD_REQUEST,
                    "Hay una decisión pendiente para el grupo de correo " + esperado.getKey() + ".");
            GrupoCorreoRow grupo = catalogo.get(esperado.getKey());
            if (grupo == null) throw error(HttpStatus.CONFLICT,
                    "El grupo de correo " + esperado.getKey() + " no existe en el catálogo.");
            int idGuardado = item.path("idGrupoCorreo").asInt(0);
            if (idGuardado < 1 || idGuardado != grupo.id()) throw error(HttpStatus.CONFLICT,
                    "El correo del grupo no coincide con el registro del catálogo guardado.");
            if ("HABILITAR".equals(decision)) habilitados.add(grupo);
        }
        if (!porCorreo.isEmpty()) throw error(HttpStatus.BAD_REQUEST,
                "La preparación incluye grupos de correo que Janis no solicitó.");
        return habilitados.stream().collect(java.util.stream.Collectors.toMap(GrupoCorreoRow::id,
                g -> g, (a, b) -> a, LinkedHashMap::new)).values().stream().toList();
    }

    private static String requerido(JsonNode objeto, String campo, int max, String etiqueta) {
        String valor = texto(objeto.path(campo)).trim();
        if (valor.isBlank()) throw error(HttpStatus.BAD_REQUEST, "Falta el campo obligatorio: " + etiqueta + ".");
        if (valor.length() > max) throw error(HttpStatus.BAD_REQUEST,
                etiqueta + " supera el máximo de " + max + " caracteres.");
        return valor;
    }

    private static String opcional(JsonNode objeto, String campo, int max, String etiqueta) {
        String valor = texto(objeto.path(campo)).trim();
        if (valor.length() > max) throw error(HttpStatus.BAD_REQUEST,
                etiqueta + " supera el máximo de " + max + " caracteres.");
        return valor.isBlank() ? null : valor;
    }

    private static String opcionalPiso(JsonNode objeto, String campo, String etiqueta) {
        JsonNode nodo = objeto.get(campo);
        if (nodo == null || nodo.isNull()) return null;
        String valor = nodo.asText("").trim();
        if (valor.isBlank()) return null;
        var coincidencia = java.util.regex.Pattern.compile("(?i)^(?:piso\\s*)?(\\d+)$").matcher(valor);
        if (!coincidencia.matches()) throw error(HttpStatus.BAD_REQUEST,
                etiqueta + " debe ser un entero mayor o igual a 0.");
        String normalizado;
        try { normalizado = new java.math.BigInteger(coincidencia.group(1)).toString(); }
        catch (NumberFormatException exception) {
            throw error(HttpStatus.BAD_REQUEST, etiqueta + " debe ser un entero mayor o igual a 0.");
        }
        if (normalizado.length() > 30) throw error(HttpStatus.BAD_REQUEST,
                etiqueta + " supera el máximo de 30 dígitos.");
        return normalizado;
    }

    private static Integer opcionalEntero(JsonNode objeto, String campo, String etiqueta) {
        JsonNode nodo = objeto.get(campo);
        if (nodo == null || nodo.isNull()) return null;
        String valor = nodo.asText("").trim();
        if (valor.isBlank()) return null;
        if (!valor.matches("[+-]?\\d+")) throw error(HttpStatus.BAD_REQUEST,
                etiqueta + " debe ser un número entero.");
        try { return Integer.valueOf(valor); }
        catch (NumberFormatException exception) {
            throw error(HttpStatus.BAD_REQUEST, etiqueta + " está fuera del rango permitido para un entero.");
        }
    }

    private static String valorSnapshot(String value) { return value == null || value.isBlank() ? null : value; }

    private static String decision(JsonNode nodo, String etiqueta) {
        String valor = texto(nodo).toUpperCase(Locale.ROOT);
        if (!DECISIONES.contains(valor)) throw error(HttpStatus.BAD_REQUEST,
                "La decisión para " + etiqueta + " es inválida.");
        return valor;
    }

    private static boolean solicitaMethasys(JsonNode valor) {
        if (valor.isBoolean()) return valor.asBoolean();
        String texto = texto(valor).trim().toLowerCase(Locale.ROOT);
        return Set.of("sí", "si", "true", "1").contains(texto);
    }

    private static String texto(JsonNode nodo) { return nodo == null || nodo.isMissingNode() || nodo.isNull() ? "" : nodo.asText(""); }

    private static String normalizarRut(String rut) {
        String limpio = rut == null ? "" : rut.replace(".", "").replaceAll("\\s", "").toUpperCase(Locale.ROOT);
        limpio = limpio.replaceAll("-", "");
        if (!limpio.matches("[0-9]{7,8}[0-9K]")) return null;
        return limpio.substring(0, limpio.length() - 1) + "-" + limpio.charAt(limpio.length() - 1);
    }

    private static boolean rutValido(String rut) {
        String[] partes = rut.split("-");
        if (partes.length != 2) return false;
        int suma = 0, factor = 2;
        for (int i = partes[0].length() - 1; i >= 0; i--) {
            suma += Character.digit(partes[0].charAt(i), 10) * factor;
            factor = factor == 7 ? 2 : factor + 1;
        }
        int dv = 11 - suma % 11;
        String esperado = dv == 11 ? "0" : dv == 10 ? "K" : Integer.toString(dv);
        return esperado.equals(partes[1]);
    }

    private static ResponseStatusException error(HttpStatus status, String mensaje) {
        return new ResponseStatusException(status, mensaje);
    }

    private record EntradaAcceso(String fuente, String claveOrigen, String codigo, String decision,
                                 String permisoOriginal, String permisoPreparado,
                                 Integer idSistema, String perfil) {}
    private record ValidacionRecursos(Map<Integer, AccesoPreparado> accesos, List<Integer> grupos,
                                      List<CarpetaEvaluada> carpetasEvaluadas,
                                      Integer idFuncionarioReferenciaMethasys,
                                      List<SistemaRow> perfilesMethasysEvaluados,
                                      String decisionGlobalMethasys) {}
    private record CarpetaEvaluada(String claveOrigen, String codigo, String nombre,
                                   String permisoOriginal, String permisoSeleccionado,
                                   String decision, String permisoAplicado) {}
    private static final class AccesoPreparado {
        private final Integer idSistema;
        private final String codigo;
        private final String nombre;
        private final Set<String> perfiles = new LinkedHashSet<>();
        private String observaciones;
        private String permiso;
        private boolean habilitar;
        private AccesoPreparado(Integer idSistema, String codigo, String nombre) { this.idSistema = idSistema; this.codigo = codigo; this.nombre = nombre; }
        private Integer idSistema() { return idSistema; }
        private String codigo() { return codigo; }
        private String nombre() { return nombre; }
        private String observaciones() { return observaciones; }
        private String permiso() { return permiso; }
    }
}
