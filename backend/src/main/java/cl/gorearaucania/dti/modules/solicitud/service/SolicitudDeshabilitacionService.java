package cl.gorearaucania.dti.modules.solicitud.service;

import cl.gorearaucania.dti.modules.activo.dto.AsignacionDtos.DevolucionRequest;
import cl.gorearaucania.dti.modules.activo.service.AsignacionService;
import cl.gorearaucania.dti.modules.activo.service.HistorialActivoService;
import cl.gorearaucania.dti.modules.solicitud.dto.SolicitudDeshabilitacionDtos.*;
import cl.gorearaucania.dti.modules.solicitud.repository.SolicitudDeshabilitacionRepository;
import cl.gorearaucania.dti.modules.solicitud.repository.SolicitudDeshabilitacionRepository.*;
import cl.gorearaucania.dti.modules.solicitud.repository.SolicitudDeshabilitacionChecklistRepository;
import cl.gorearaucania.dti.modules.solicitud.repository.SolicitudDeshabilitacionChecklistRepository.*;
import cl.gorearaucania.dti.security.ActorActual;
import cl.gorearaucania.dti.security.AuthRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
public class SolicitudDeshabilitacionService {
    private static final Pattern RUT_PUNTUADO = Pattern.compile(
            "^(?<cuerpo>[0-9]{1,2}(?:\\.[0-9]{3}){2})-(?<dv>[0-9Kk])$");
    private static final Pattern RUT_SIN_PUNTOS = Pattern.compile(
            "^(?<cuerpo>[0-9]{7,8})-?(?<dv>[0-9Kk])$");
    private static final Pattern EMAIL = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    private final SolicitudDeshabilitacionRepository repository;
    private final AsignacionService asignaciones;
    private final AuthRepository auth;
    private final ObjectMapper mapper;
    private final SolicitudDeshabilitacionChecklistRepository checklistRepository;
    private final HistorialActivoService historialActivo;

    public SolicitudDeshabilitacionService(SolicitudDeshabilitacionRepository repository,
            AsignacionService asignaciones, AuthRepository auth, ObjectMapper mapper,
            SolicitudDeshabilitacionChecklistRepository checklistRepository,HistorialActivoService historialActivo) {
        this.repository=repository; this.asignaciones=asignaciones; this.auth=auth; this.mapper=mapper;
        this.checklistRepository=checklistRepository;this.historialActivo=historialActivo;
    }

    @Transactional(readOnly = true)
    public SolicitudDeshabilitacionPreviewDto vistaPrevia(int id) { return construirVistaPrevia(id,false); }

    @Transactional
    public ChecklistDto checklist(int id) {
        SolicitudRow solicitud=repository.buscarSolicitud(id,true)
                .orElseThrow(()->error(HttpStatus.NOT_FOUND,"No existe la solicitud indicada."));
        if(!"Deshabilitacion".equals(solicitud.tipo())) throw error(HttpStatus.CONFLICT,"La solicitud no es de deshabilitación.");
        SolicitudDeshabilitacionPreviewDto preview=construirVistaPrevia(id,true);
        return reconciliarChecklist(id,preview);
    }

    @Transactional
    public ChecklistDto marcarTarea(int solicitudId,long tareaId,long version,boolean completada) {
        SolicitudRow solicitud=repository.buscarSolicitud(solicitudId,true)
                .orElseThrow(()->error(HttpStatus.NOT_FOUND,"No existe la solicitud indicada."));
        if(!"Deshabilitacion".equals(solicitud.tipo())) throw error(HttpStatus.CONFLICT,"La solicitud no es de deshabilitación.");
        if(!List.of("Recibida","Pendiente","En Proceso").contains(solicitud.estado()))
            throw error(HttpStatus.CONFLICT,"La solicitud ya no acepta cambios en el checklist.");
        SolicitudDeshabilitacionPreviewDto preview=construirVistaPrevia(solicitudId,true);
        ChecklistDto actual=reconciliarChecklist(solicitudId,preview);
        TareaChecklistDto tarea=actual.tareas().stream().filter(t->t.idTarea()==tareaId && t.vigente()).findFirst()
                .orElseThrow(()->error(HttpStatus.CONFLICT,"La tarea ya no corresponde a una relación vigente. Actualiza el checklist."));
        if(tarea.version()!=version) throw error(HttpStatus.CONFLICT,"La tarea fue modificada por otra persona. Actualiza el checklist antes de continuar.");
        if(tarea.completada()==completada) return actual;
        if(!checklistRepository.marcar(solicitudId,tareaId,version,completada,ActorActual.idFuncionario()))
            throw error(HttpStatus.CONFLICT,"La tarea cambió en paralelo. Actualiza el checklist antes de continuar.");
        repository.marcarPendienteSiRecibida(solicitudId);
        return leerChecklist(solicitudId);
    }

    @Transactional
    public EjecucionResponse ejecutar(int id, EjecucionRequest request) {
        if(request==null || request.snapshotToken()==null || request.snapshotToken().isBlank()
                || request.revisionChecklist()==null || request.snapshotChecklist()==null || request.snapshotChecklist().isBlank())
            throw error(HttpStatus.BAD_REQUEST,"Debes revisar la vista previa y el checklist antes de ejecutar.");
        SolicitudRow solicitud=repository.buscarSolicitud(id,true).orElseThrow(()->error(HttpStatus.NOT_FOUND,"No existe la solicitud indicada."));
        if(!"Deshabilitacion".equals(solicitud.tipo())) throw error(HttpStatus.CONFLICT,"La solicitud no es de deshabilitación.");
        if(!List.of("Recibida","Pendiente","En Proceso").contains(solicitud.estado()))
            throw error(HttpStatus.CONFLICT,"La solicitud ya está procesada y no puede ejecutarse nuevamente.");
        JsonNode json=leerJson(solicitud.json());
        String rut=normalizarRut(texto(funcionarioOrigen(json).path("rut")));
        if(rut==null || !rutValido(rut)) throw error(HttpStatus.CONFLICT,"El RUT original no es válido; no se puede identificar al funcionario.");
        List<FuncionarioRow> candidatos=repository.buscarFuncionarioPorRut(rut,true);
        if(candidatos.size()!=1) throw error(HttpStatus.CONFLICT,"La identidad no es única o ya no coincide con un funcionario.");
        FuncionarioRow funcionario=candidatos.getFirst();
        if(!"Activo".equals(funcionario.estado())) throw error(HttpStatus.CONFLICT,"El funcionario ya no está en estado Activo.");

        SolicitudDeshabilitacionPreviewDto actual=construirVistaPrevia(solicitud,json,funcionario,true);
        ChecklistDto checklistActual=reconciliarChecklist(id,actual);
        if(checklistActual.revision()!=request.revisionChecklist()
                || !MessageDigest.isEqual(checklistActual.snapshotHash().getBytes(StandardCharsets.UTF_8),
                    request.snapshotChecklist().getBytes(StandardCharsets.UTF_8)))
            throw error(HttpStatus.CONFLICT,"El checklist cambió desde la revisión. Actualízalo antes de aprobar.");
        if(!checklistActual.permiteAprobar())
            throw error(HttpStatus.CONFLICT,"Completa todas las tareas operativas vigentes antes de aprobar la deshabilitación.");
        if(!actual.puedeEjecutar()) throw error(HttpStatus.CONFLICT,"La solicitud tiene bloqueos. Resuélvelos y vuelve a revisar la identidad y las relaciones.");
        if(!MessageDigest.isEqual(actual.snapshotToken().getBytes(StandardCharsets.UTF_8),request.snapshotToken().getBytes(StandardCharsets.UTF_8)))
            throw error(HttpStatus.CONFLICT,"Los datos cambiaron desde la vista previa. Revisa nuevamente antes de ejecutar.");

        int actor=ActorActual.idFuncionario();
        List<ActivoDto> activos=actual.activos();
        for(CorreccionPendienteDto correccion:actual.correccionesPendientes()) {
            if(repository.cancelarCorreccion(correccion.idCorreccion(),actor)!=1)
                throw error(HttpStatus.CONFLICT,"Una corrección pendiente cambió durante la deshabilitación. Revisa nuevamente la solicitud.");
            historialActivo.registrarCorreccion(correccion.idActivo(),actor,funcionario.id(),correccion.idAsignacion(),
                    correccion.idCorreccion(),"Solicitud de corrección cancelada automáticamente por deshabilitación del funcionario.\nMotivo original: "+
                            (correccion.motivo()==null||correccion.motivo().isBlank()?"—":correccion.motivo().trim()));
        }
        for(ActivoDto activo:activos) {
            var resultado=asignaciones.devolverPorDeshabilitacion(activo.idAsignacion(),new DevolucionRequest(
                    "Deshabilitación integral de funcionario", "STOCK",
                    "Liberación automática a stock general por solicitud " + solicitud.codigo()));
            if(!"Devuelto".equals(resultado.estadoCustodia()) || !"Disponible".equals(resultado.estadoOperativo()))
                throw error(HttpStatus.CONFLICT,"No se pudo devolver correctamente el activo " + activo.idActivo() + ".");
        }
        int accesos=repository.deshabilitarAccesos(funcionario.id(),actor);
        int grupos=repository.deshabilitarGrupos(funcionario.id());
        int subordinadosSinJefatura=repository.quitarRelacionesJefatura(funcionario.id());
        if(subordinadosSinJefatura!=actual.subordinados().size())
            throw error(HttpStatus.CONFLICT,"Las relaciones de jefatura cambiaron durante la revisión. Actualiza la solicitud antes de aprobar.");
        auth.invalidarCodigos(funcionario.id());
        if(repository.devolverEstadoOperativo(funcionario.id(),actor)!=1)
            throw error(HttpStatus.CONFLICT,"El estado del funcionario cambió durante la ejecución.");

        JsonNode auditJson=auditoria(solicitud,funcionario,actual,checklistActual,activos.size(),accesos,grupos,subordinadosSinJefatura);
        var auditoria=repository.insertarAuditoria(id,funcionario.id(),actor,auditJson.toString());
        if(repository.marcarProcesada(id)!=1) throw error(HttpStatus.CONFLICT,"La solicitud cambió de estado y no pudo marcarse como procesada.");
        return new EjecucionResponse(id,solicitud.codigo(),"Procesada",funcionario.id(),auditoria.id(),auditoria.fecha(),
                activos.size(),accesos,grupos,"Activo","Desactivado",auditJson);
    }

    private ChecklistDto reconciliarChecklist(int solicitudId,SolicitudDeshabilitacionPreviewDto preview) {
        checklistRepository.crearCabecera(solicitudId);
        checklistRepository.cabecera(solicitudId,true).orElseThrow();
        List<NuevaTarea> actuales=new ArrayList<>();
        for(AccesoDto acceso:preview.accesos()) {
            String clave="ACCESO:"+acceso.idAcceso();
            String detalle=acceso.codigo();
            actuales.add(nuevaTarea(clave,"ACCESO",acceso.idAcceso(),acceso.categoria(),acceso.nombre(),detalle,
                    Map.of("idAcceso",acceso.idAcceso(),"idSistema",acceso.idSistema(),"codigo",acceso.codigo(),
                            "categoria",acceso.categoria(),"subcategoria",acceso.subcategoria()==null?"":acceso.subcategoria(),
                            "nombre",acceso.nombre(),"permiso",acceso.permisoCarpeta()==null?"":acceso.permisoCarpeta(),
                            "perfiles",acceso.perfiles()==null?"":acceso.perfiles())));
        }
        for(GrupoCorreoDto grupo:preview.gruposCorreo()) {
            actuales.add(nuevaTarea("GRUPO_CORREO:"+grupo.idGrupoCorreo(),"GRUPO_CORREO",grupo.idGrupoCorreo(),
                    "Grupos de correo",grupo.nombre(),grupo.correo(),Map.of("idGrupoCorreo",grupo.idGrupoCorreo(),
                            "nombre",grupo.nombre(),"correo",grupo.correo())));
        }
        for(ActivoDto activo:preview.activos()) {
            actuales.add(nuevaTarea("ACTIVO:"+activo.idAsignacion(),"ACTIVO",activo.idAsignacion(),"Activos asignados",
                    activo.identificador()==null?"Activo #"+activo.idActivo():activo.identificador(),
                    String.join(" · ",java.util.stream.Stream.of(activo.tipo(),
                            activo.numeroSerie()==null?null:"Serie "+activo.numeroSerie()).filter(v->v!=null&&!v.isBlank()).toList()),
                    Map.of("idAsignacion",activo.idAsignacion(),"idActivo",activo.idActivo(),"identificador",activo.identificador()==null?"":activo.identificador(),
                            "tipo",activo.tipo(),"marca",activo.marca(),"modelo",activo.modelo(),"serie",activo.numeroSerie()==null?"":activo.numeroSerie(),
                            "estadoActivo",activo.estadoActivo(),"idBodega",activo.idBodega()==null?0:activo.idBodega(),"estadoCustodia",activo.estadoCustodia())));
        }

        List<Tarea> anteriores=checklistRepository.tareas(solicitudId,true);
        java.util.Map<String,Tarea> porClave=anteriores.stream().collect(java.util.stream.Collectors.toMap(Tarea::clave,t->t));
        java.util.Set<String> clavesActuales=new java.util.HashSet<>();
        boolean huboCambios=false;
        for(NuevaTarea actual:actuales) {
            clavesActuales.add(actual.clave());
            Tarea anterior=porClave.get(actual.clave());
            if(anterior==null) { checklistRepository.insertar(solicitudId,actual); huboCambios=true; }
            else if(!anterior.vigente() || !anterior.huella().equals(actual.huella())) {
                checklistRepository.actualizarSnapshot(anterior.id(),actual);
                huboCambios=true;
            }
        }
        for(Tarea anterior:anteriores) if(anterior.vigente()&&!clavesActuales.contains(anterior.clave())) {
            checklistRepository.marcarDesaparecida(anterior.id(),true);
            huboCambios=true;
        }
        String hash=hashChecklist(actuales);
        Cabecera header=checklistRepository.cabecera(solicitudId,true).orElseThrow();
        if(!header.snapshotHash().equals(hash)) huboCambios=true;
        checklistRepository.actualizarCabecera(solicitudId,hash,huboCambios);
        return leerChecklist(solicitudId);
    }

    private NuevaTarea nuevaTarea(String clave,String tipo,int relationId,String categoria,String titulo,String detalle,
            Map<String,Object> snapshot) {
        try {
            String json=mapper.writeValueAsString(new java.util.TreeMap<>(snapshot));
            return new NuevaTarea(clave,tipo,relationId,categoria,titulo,detalle,
                    HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(json.getBytes(StandardCharsets.UTF_8))),json);
        } catch(Exception ex) { throw error(HttpStatus.INTERNAL_SERVER_ERROR,"No se pudo construir la huella del checklist."); }
    }

    private String hashChecklist(List<NuevaTarea> tasks) {
        try {
            String value=tasks.stream().sorted(java.util.Comparator.comparing(NuevaTarea::clave))
                    .map(t->t.clave()+":"+t.huella()).collect(java.util.stream.Collectors.joining("\n"));
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch(Exception ex) { throw error(HttpStatus.INTERNAL_SERVER_ERROR,"No se pudo generar la huella del checklist."); }
    }

    private ChecklistDto leerChecklist(int solicitudId) {
        Cabecera header=checklistRepository.cabecera(solicitudId,false).orElseThrow();
        List<TareaChecklistDto> tasks=checklistRepository.tareas(solicitudId,false).stream().map(t->new TareaChecklistDto(
                t.id(),t.clave(),t.tipoRelacion(),t.idRelacion(),t.categoria(),t.titulo(),t.detalle(),t.vigente(),t.completada(),
                t.version(),t.idFuncionarioUltimaMarca(),t.ultimaMarcaNombre(),t.fechaUltimaMarca(),
                t.tipoActivo(),t.modeloActivo(),t.numeroSerie())).toList();
        int current=(int)tasks.stream().filter(TareaChecklistDto::vigente).count();
        int complete=(int)tasks.stream().filter(t->t.vigente()&&t.completada()).count();
        return new ChecklistDto(solicitudId,header.revision(),header.snapshotHash(),current,complete,current==complete,
                List.copyOf(tasks));
    }

    private SolicitudDeshabilitacionPreviewDto construirVistaPrevia(int id,boolean bloquear) {
        SolicitudRow solicitud=repository.buscarSolicitud(id,bloquear).orElseThrow(()->error(HttpStatus.NOT_FOUND,"No existe la solicitud indicada."));
        if(!"Deshabilitacion".equals(solicitud.tipo())) throw error(HttpStatus.CONFLICT,"La solicitud no es de deshabilitación.");
        JsonNode json=leerJson(solicitud.json());
        String rut=normalizarRut(texto(funcionarioOrigen(json).path("rut")));
        FuncionarioRow funcionario=null;
        if(rut!=null && rutValido(rut)) {
            List<FuncionarioRow> encontrados=repository.buscarFuncionarioPorRut(rut,bloquear);
            if(encontrados.size()==1) funcionario=encontrados.getFirst();
        }
        return construirVistaPrevia(solicitud,json,funcionario,bloquear);
    }

    private SolicitudDeshabilitacionPreviewDto construirVistaPrevia(SolicitudRow solicitud,JsonNode json,
            FuncionarioRow funcionario,boolean bloquear) {
        JsonNode origen=funcionarioOrigen(json);
        String rutTexto=texto(origen.path("rut"));
        String rut=normalizarRut(rutTexto);
        List<String> bloqueos=new ArrayList<>();
        if(rut==null || !rutValido(rut)) bloqueos.add("El RUT recibido no es válido.");
        int cantidad=rut==null?0:repository.contarRutNormalizado(rut.replace("-",""));
        if(rut!=null && cantidad==0) bloqueos.add("No existe un funcionario con el RUT recibido.");
        if(rut!=null && cantidad>1) bloqueos.add("Hay más de un funcionario con el RUT normalizado recibido.");
        String nombreRecibido=nombreRecibido(origen);
        if(nombreRecibido.isBlank()) bloqueos.add("Janis no informó un nombre suficiente para verificar la identidad.");
        boolean nombreCoincide=funcionario!=null && normalizarTexto(nombreRecibido).equals(normalizarTexto(funcionario.nombre()));
        if(funcionario!=null && !nombreCoincide) bloqueos.add("El nombre recibido no coincide con el funcionario registrado.");
        String correoInstitucional=primerNoVacio(origen.path("correoInstitucional"),origen.path("emailInstitucional"));
        if(!correoInstitucional.isBlank() && !EMAIL.matcher(correoInstitucional).matches())
            bloqueos.add("El correo institucional recibido no tiene un formato válido.");
        if(funcionario!=null && !correoInstitucional.isBlank() && !correoInstitucional.equalsIgnoreCase(funcionario.correoInstitucional()))
            bloqueos.add("El correo institucional recibido no coincide con el registrado.");
        if(funcionario!=null && !"Activo".equals(funcionario.estado()))
            bloqueos.add("El estado operativo es incompatible: " + funcionario.estado() + ".");
        if(!List.of("Recibida","Pendiente","En Proceso").contains(solicitud.estado()))
            bloqueos.add("La solicitud ya está procesada o rechazada.");

        int funcionarioId=funcionario==null?-1:funcionario.id();
        List<ActivoRow> activosRows=funcionario==null?List.of():repository.listarActivosFuncionario(funcionarioId,bloquear);
        List<ActivoDto> activos=activosRows.stream().map(row->{
            String bloqueo=null;
            boolean custodiaLiberable="Vigente".equals(row.estadoCustodia())
                    || ("Pendiente_Correccion".equals(row.estadoCustodia())&&row.correccionPendiente());
            if(!custodiaLiberable) bloqueo="La custodia del activo no es liberable.";
            else if(!"Asignado".equals(row.estadoActivo()) || row.idBodega()!=null || row.custodiasVigentes()!=1)
                bloqueo="La asignación y el estado actual del activo son inconsistentes.";
            if(bloqueo!=null) bloqueos.add("Activo " + row.idActivo() + ": " + bloqueo);
            return new ActivoDto(row.idAsignacion(),row.idActivo(),row.identificador(),row.tipo(),row.marca(),row.modelo(),
                    row.serie(),row.estadoActivo(),row.idBodega(),row.estadoCustodia(),bloqueo==null,bloqueo);
        }).toList();
        List<AccesoRow> accesoRows=funcionario==null?List.of():repository.listarAccesosHabilitados(funcionarioId,bloquear);
        List<AccesoDto> accesos=accesoRows.stream().map(a->new AccesoDto(a.idAcceso(),a.idSistema(),a.codigo(),a.categoria(),
                a.subcategoria(),a.nombre(),a.estado(),a.permiso(),a.perfiles(),"Deshabilitar")).toList();
        List<GrupoCorreoRow> groupRows=funcionario==null?List.of():repository.listarGruposHabilitados(funcionarioId,bloquear);
        List<GrupoCorreoDto> grupos=groupRows.stream().map(g->new GrupoCorreoDto(g.id(),g.nombre(),g.correo(),g.estado())).toList();
        List<SubordinadoDto> subordinados=(funcionario==null?List.<SubordinadoRow>of():repository.listarSubordinados(funcionarioId,bloquear))
                .stream().map(s->new SubordinadoDto(s.id(),s.rut(),s.nombre(),s.cargo())).toList();
        List<CorreccionPendienteDto> correcciones=(funcionario==null?List.<CorreccionPendienteRow>of():repository.listarCorreccionesPendientes(funcionarioId,bloquear))
                .stream().map(c->new CorreccionPendienteDto(c.idCorreccion(),c.idAsignacion(),c.idActivo(),c.idSolicitante(),c.motivo())).toList();
        List<String> relacionadas=(rut==null?List.<String>of():repository.solicitudesRelacionadas(rut.replace("-",""),solicitud.id()));
        if(!relacionadas.isEmpty()) bloqueos.add("Existe otra solicitud de deshabilitación pendiente para este RUT.");

        IdentidadDto identidad=new IdentidadDto(rutTexto,nombreRecibido,correoInstitucional,
                funcionario==null?null:funcionario.id(),funcionario==null?null:funcionario.rut(),
                funcionario==null?null:funcionario.nombre(),funcionario==null?null:funcionario.correoInstitucional(),
                funcionario==null?null:funcionario.unidad(),funcionario==null?null:funcionario.cargo(),
                funcionario==null?null:funcionario.estado(),funcionario==null?"No identificado":
                bloqueos.stream().anyMatch(s->s.contains("RUT")||s.contains("nombre")||s.contains("correo institucional"))?"Inconsistente":"Identidad verificada");
        boolean verificada=funcionario!=null && cantidad==1 && nombreCoincide
                && (correoInstitucional.isBlank() || correoInstitucional.equalsIgnoreCase(funcionario.correoInstitucional()));
        boolean puede=verificada && bloqueos.isEmpty();
        PreviewSnapshot snapshot=new PreviewSnapshot(solicitud.id(),solicitud.codigo(),solicitud.estado(),solicitud.json(),identidad,
                activos,accesos,grupos,subordinados,correcciones,relacionadas,bloqueos);
        return new SolicitudDeshabilitacionPreviewDto(solicitud.id(),solicitud.codigo(),solicitud.estado(),solicitud.recepcion(),json,
                identidad,activos,accesos,grupos,subordinados,correcciones,relacionadas,List.copyOf(bloqueos),verificada,puede,hash(snapshot));
    }

    private JsonNode auditoria(SolicitudRow solicitud,FuncionarioRow funcionario,SolicitudDeshabilitacionPreviewDto preview,
            ChecklistDto checklist,int cantidadActivos,int accesos,int grupos,int subordinadosSinJefatura) {
        try {
            Map<String,Object> data=new java.util.LinkedHashMap<>();
            data.put("snapshotVersion",1); data.put("codigoSolicitud",solicitud.codigo()); data.put("idSolicitud",solicitud.id());
            data.put("idFuncionario",funcionario.id()); data.put("rut",funcionario.rut()); data.put("nombre",funcionario.nombre());
            data.put("estadoAnterior","Activo"); data.put("estadoNuevo","Desactivado"); data.put("ejecutadoPor",ActorActual.idFuncionario());
            data.put("fechaEjecucion",java.time.OffsetDateTime.now().toString()); data.put("activosDevueltos",preview.activos());
            data.put("accesosDeshabilitados",preview.accesos()); data.put("gruposCorreoDeshabilitados",preview.gruposCorreo());
            data.put("relacionesJefaturaEliminadas",preview.subordinados());
            data.put("cantidadJefaturasEliminadas",subordinadosSinJefatura);
            data.put("correccionesCanceladas",preview.correccionesPendientes());
            data.put("solicitudesRelacionadas",preview.solicitudesRelacionadas());
            data.put("cantidadActivosDevueltos",cantidadActivos); data.put("cantidadAccesosDeshabilitados",accesos);
            data.put("cantidadGruposDeshabilitados",grupos);
            data.put("revisionChecklist",checklist.revision()); data.put("snapshotChecklist",checklist.snapshotHash());
            data.put("checklistTareas",checklist.tareas());
            return mapper.readTree(mapper.writeValueAsString(data));
        } catch(JacksonException ex) { throw error(HttpStatus.INTERNAL_SERVER_ERROR,"No se pudo generar la auditoría de deshabilitación."); }
    }

    private JsonNode leerJson(String json) {
        try { return mapper.readTree(json); }
        catch(JacksonException e) { throw error(HttpStatus.INTERNAL_SERVER_ERROR,"No se pudo leer el JSON original de la solicitud."); }
    }
    private String hash(PreviewSnapshot snapshot) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(mapper.writeValueAsBytes(snapshot))); }
        catch(Exception e) { throw error(HttpStatus.INTERNAL_SERVER_ERROR,"No se pudo generar la huella de revisión."); }
    }
    private static JsonNode funcionarioOrigen(JsonNode json) {
        JsonNode usuario=json.path("usuario");
        JsonNode funcionario=json.path("funcionario");
        if (usuario.isObject() && !texto(usuario.path("rut")).isBlank()) return usuario;
        if (funcionario.isObject() && !texto(funcionario.path("rut")).isBlank()) return funcionario;
        return usuario.isObject()?usuario:funcionario;
    }
    private static String nombreRecibido(JsonNode origen) {
        String nombre=texto(origen.path("nombreCompleto"));
        if(nombre.isBlank()) nombre=texto(origen.path("nombre"));
        if(nombre.isBlank()) nombre=String.join(" ",List.of("primerNombre","segundoNombre","primerApellido","segundoApellido")
                .stream().map(k->texto(origen.path(k))).filter(s->!s.isBlank()).toList());
        return nombre.trim().replaceAll("\\s+"," ");
    }
    private static String primerNoVacio(JsonNode a,JsonNode b) { String x=texto(a).trim();return x.isBlank()?texto(b).trim():x; }
    private static String texto(JsonNode n) { return n==null||n.isNull()||n.isMissingNode()?"":n.asText(""); }
    private static String normalizarRut(String input) {
        String value=input==null?"":input.trim();
        var puntuado=RUT_PUNTUADO.matcher(value);
        var simple=RUT_SIN_PUNTOS.matcher(value);
        String cuerpo;
        String dv;
        if(puntuado.matches()) {
            cuerpo=puntuado.group("cuerpo").replace(".","");
            dv=puntuado.group("dv");
        } else if(simple.matches()) {
            cuerpo=simple.group("cuerpo");
            dv=simple.group("dv");
        } else {
            return null;
        }
        return cuerpo+"-"+dv.toUpperCase(Locale.ROOT);
    }
    private static boolean rutValido(String rut) {
        if(rut==null || !rut.contains("-")) return false;
        String[] p=rut.split("-");int suma=0,factor=2;
        for(int i=p[0].length()-1;i>=0;i--){suma+=Character.digit(p[0].charAt(i),10)*factor;factor=factor==7?2:factor+1;}
        int dv=11-suma%11;String esperado=dv==11?"0":dv==10?"K":Integer.toString(dv);return esperado.equals(p[1]);
    }
    private static String normalizarTexto(String value) {
        return Normalizer.normalize(value==null?"":value.trim().replaceAll("\\s+"," "),Normalizer.Form.NFD)
                .replaceAll("\\p{M}+","").toLowerCase(Locale.ROOT);
    }
    private static ResponseStatusException error(HttpStatus status,String message) { return new ResponseStatusException(status,message); }
    private record PreviewSnapshot(int idSolicitud,String codigo,String estado,String json,IdentidadDto identidad,
            List<ActivoDto> activos,List<AccesoDto> accesos,List<GrupoCorreoDto> gruposCorreo,
            List<SubordinadoDto> subordinados,List<CorreccionPendienteDto> correccionesPendientes,
            List<String> solicitudesRelacionadas,List<String> bloqueos) {}
}
