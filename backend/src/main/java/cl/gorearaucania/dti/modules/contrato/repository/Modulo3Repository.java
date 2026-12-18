package cl.gorearaucania.dti.modules.contrato.repository;

import cl.gorearaucania.dti.modules.contrato.dto.Modulo3Dtos.*;
import cl.gorearaucania.dti.modules.contrato.entity.CatEstadoLicitacionEntity;
import cl.gorearaucania.dti.modules.contrato.entity.CatTipoContratoEntity;
import cl.gorearaucania.dti.modules.contrato.entity.ContratoEntity;
import cl.gorearaucania.dti.modules.contrato.entity.GarantiaEntity;
import cl.gorearaucania.dti.modules.contrato.entity.LicitacionEntity;
import cl.gorearaucania.dti.modules.licencia.entity.ProveedorLicenciaEntity;
import cl.gorearaucania.dti.modules.licencia.repository.ProveedorLicenciaJpaRepository;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Compatibility facade used by the existing service layer, implemented with JPA. */
@Repository
@Transactional
public class Modulo3Repository {
    private final EntityManager entityManager;
    private final CatEstadoLicitacionJpaRepository estados;
    private final CatTipoContratoJpaRepository tiposContrato;
    private final LicitacionJpaRepository licitaciones;
    private final ContratoJpaRepository contratos;
    private final GarantiaJpaRepository garantias;
    private final ProveedorLicenciaJpaRepository proveedores;

    public Modulo3Repository(EntityManager entityManager, CatEstadoLicitacionJpaRepository estados,
            CatTipoContratoJpaRepository tiposContrato, LicitacionJpaRepository licitaciones,
            ContratoJpaRepository contratos, GarantiaJpaRepository garantias,
            ProveedorLicenciaJpaRepository proveedores) {
        this.entityManager = entityManager;
        this.estados = estados;
        this.tiposContrato = tiposContrato;
        this.licitaciones = licitaciones;
        this.contratos = contratos;
        this.garantias = garantias;
        this.proveedores = proveedores;
    }

    @Transactional(readOnly = true)
    public List<CatalogoEstado> estadosLicitacion() {
        return estados.findAllOrdenados().stream().map(e -> new CatalogoEstado(e.getId(), e.getNombre(), e.getOrden())).toList();
    }

    @Transactional(readOnly = true)
    public List<CatalogoTipoContrato> tiposContrato() {
        return tiposContrato.findAllActivosOrdenados().stream()
                .map(t -> new CatalogoTipoContrato(t.getId(), t.getNombre(), t.getDescripcion(), t.isActivo())).toList();
    }

    @Transactional(readOnly = true)
    public List<String> estadosContrato() {
        return scalarStrings("SELECT unnest(enum_range(NULL::public.contrato_estado))::text ORDER BY 1");
    }

    @Transactional(readOnly = true)
    public List<String> tiposGarantia() {
        return scalarStrings("SELECT unnest(enum_range(NULL::public.garantia_tipo))::text ORDER BY 1");
    }

    @Transactional(readOnly = true)
    public boolean existeEstado(Integer id) { return id != null && estados.existsById(id); }

    @Transactional(readOnly = true)
    public boolean existeNumeroLicitacion(String numero) {
        return numero != null && licitaciones.existsByNumeroLicitacionId(numero);
    }

    @Transactional(readOnly = true)
    public boolean existeTipo(Integer id) {
        return id != null && tiposContrato.findById(id).map(CatTipoContratoEntity::isActivo).orElse(false);
    }

    @Transactional(readOnly = true)
    public boolean existeProveedor(Integer id) { return id != null && proveedores.existsById(id); }

    @Transactional(readOnly = true)
    public boolean existeRutProveedorNormalizado(String rut) {
        return Boolean.TRUE.equals(entityManager.createNativeQuery("""
                SELECT EXISTS(SELECT 1 FROM public.proveedor
                WHERE regexp_replace(upper(btrim(rut_proveedor)), '[.[:space:]-]', '', 'g')=:rut)
                """).setParameter("rut", rut).getSingleResult());
    }

    public ProveedorM3Dto crearProveedor(String rut, String razonSocial, String correo) {
        ProveedorLicenciaEntity entity = proveedores.saveAndFlush(new ProveedorLicenciaEntity(rut, razonSocial, correo));
        return new ProveedorM3Dto(entity.getIdProveedor(), entity.getRutProveedor(), entity.getRazonSocial(), entity.getContactoEmail());
    }

    @Transactional(readOnly = true)
    public boolean existeLicitacion(Integer id) { return id != null && licitaciones.existsById(id); }

    @Transactional(readOnly = true)
    public boolean existeContrato(Integer id) { return id != null && contratos.existsById(id); }

    @Transactional(readOnly = true)
    public boolean esDescendiente(int ancestor, int candidate) {
        return Boolean.TRUE.equals(entityManager.createNativeQuery("""
                WITH RECURSIVE descendientes(id) AS (
                    SELECT id_contrato FROM public.contrato WHERE id_contrato_origen=:ancestor
                    UNION SELECT c.id_contrato FROM public.contrato c JOIN descendientes d ON c.id_contrato_origen=d.id
                ) SELECT EXISTS(SELECT 1 FROM descendientes WHERE id=:candidate)
                """).setParameter("ancestor", ancestor).setParameter("candidate", candidate).getSingleResult());
    }

    @Transactional(readOnly = true)
    public long contarLicitaciones(String q, Integer estado, Boolean conContrato) {
        return contarLicitaciones(q,estado,conContrato,true);
    }
    @Transactional(readOnly = true)
    public long contarLicitaciones(String q, Integer estado, Boolean conContrato,Boolean habilitada) {
        return number(entityManager.createNativeQuery("""
                SELECT count(*) FROM public.licitacion l
                WHERE l.habilitada=:habilitada AND (CAST(:estado AS integer) IS NULL OR l.id_estado_licitacion=:estado)
                  AND (CAST(:conContrato AS boolean) IS NULL OR
                       EXISTS(SELECT 1 FROM public.contrato c WHERE c.id_licitacion=l.id_licitacion)=:conContrato)
                  AND (CAST(:q AS text) IS NULL OR l.numero_licitacion_id ILIKE '%'||:q||'%'
                       OR l.nombre_licitacion ILIKE '%'||:q||'%')
                """).setParameter("estado", estado).setParameter("conContrato", conContrato).setParameter("q", q).setParameter("habilitada",habilitada).getSingleResult());
    }

    @Transactional(readOnly = true)
    public List<Licitacion> listarLicitaciones(String q, Integer estado, Boolean conContrato, int limit, int offset) {
        return listarLicitaciones(q,estado,conContrato,true,limit,offset);
    }
    @Transactional(readOnly = true)
    public List<Licitacion> listarLicitaciones(String q, Integer estado, Boolean conContrato,Boolean habilitada, int limit, int offset) {
        @SuppressWarnings("unchecked")
        List<Object[]> rows = entityManager.createNativeQuery("""
                SELECT l.id_licitacion,l.numero_licitacion_id,l.nombre_licitacion,e.id_estado_licitacion,e.nombre_estado,
                       l.url_expediente_digital,l.fecha_publicacion,l.fecha_cierre,l.fecha_adjudicacion,
                       l.fecha_resolucion_adjudicacion,l.numero_resolucion_adjudicacion,l.presupuesto_estimado,
                       l.monto_adjudicado,l.id_funcionario_ti_registro,l.fecha_registro,c.id_contrato,
                       c.numero_contrato,l.id_expediente_origen,l.habilitada
                FROM public.licitacion l JOIN public.cat_estado_licitacion e ON e.id_estado_licitacion=l.id_estado_licitacion
                LEFT JOIN LATERAL (SELECT c0.id_contrato,c0.numero_contrato FROM public.contrato c0
                    WHERE c0.id_licitacion=l.id_licitacion ORDER BY c0.id_contrato LIMIT 1) c ON TRUE
                WHERE l.habilitada=:habilitada AND (CAST(:estado AS integer) IS NULL OR l.id_estado_licitacion=:estado)
                  AND (CAST(:conContrato AS boolean) IS NULL OR
                       EXISTS(SELECT 1 FROM public.contrato c WHERE c.id_licitacion=l.id_licitacion)=:conContrato)
                  AND (CAST(:q AS text) IS NULL OR l.numero_licitacion_id ILIKE '%'||:q||'%'
                       OR l.nombre_licitacion ILIKE '%'||:q||'%')
                ORDER BY l.fecha_registro DESC,l.id_licitacion DESC LIMIT :limit OFFSET :offset
                """).setParameter("estado", estado).setParameter("conContrato", conContrato).setParameter("q", q).setParameter("habilitada",habilitada)
                .setParameter("limit", limit).setParameter("offset", offset).getResultList();
        List<Licitacion> result = rows.stream().map(this::licitacion).toList();
        if (result.isEmpty()) return result;
        Map<Integer, List<ContratoRelacionado>> related = contratosPorLicitacion(result.stream().map(Licitacion::id).toList());
        return result.stream().map(x -> withContratos(x, related.getOrDefault(x.id(), List.of()))).toList();
    }

    @Transactional(readOnly = true)
    public Licitacion obtenerLicitacion(int id) {
        @SuppressWarnings("unchecked")
        List<Object[]> rows = entityManager.createNativeQuery("""
                SELECT l.id_licitacion,l.numero_licitacion_id,l.nombre_licitacion,e.id_estado_licitacion,e.nombre_estado,
                       l.url_expediente_digital,l.fecha_publicacion,l.fecha_cierre,l.fecha_adjudicacion,
                       l.fecha_resolucion_adjudicacion,l.numero_resolucion_adjudicacion,l.presupuesto_estimado,
                       l.monto_adjudicado,l.id_funcionario_ti_registro,l.fecha_registro,c.id_contrato,
                       c.numero_contrato,l.id_expediente_origen,l.habilitada
                FROM public.licitacion l JOIN public.cat_estado_licitacion e ON e.id_estado_licitacion=l.id_estado_licitacion
                LEFT JOIN LATERAL (SELECT c0.id_contrato,c0.numero_contrato FROM public.contrato c0
                    WHERE c0.id_licitacion=l.id_licitacion ORDER BY c0.id_contrato LIMIT 1) c ON TRUE
                WHERE l.id_licitacion=:id
                """).setParameter("id", id).getResultList();
        if (rows.isEmpty()) return null;
        Licitacion result = licitacion(rows.getFirst());
        return withContratos(result, contratosPorLicitacion(List.of(id)).getOrDefault(id, List.of()));
    }

    @Transactional(readOnly = true)
    private Map<Integer, List<ContratoRelacionado>> contratosPorLicitacion(List<Integer> ids) {
        if (ids.isEmpty()) return Map.of();
        @SuppressWarnings("unchecked")
        List<Object[]> rows = entityManager.createNativeQuery("""
                SELECT id_licitacion,id_contrato,numero_contrato,nombre_contrato,fecha_inicio,fecha_termino,estado_contrato::text
                FROM public.contrato WHERE id_licitacion IN (:ids) ORDER BY id_licitacion,fecha_inicio,id_contrato
                """).setParameter("ids", ids).getResultList();
        Map<Integer, List<ContratoRelacionado>> result = new LinkedHashMap<>();
        for (Object[] r : rows) result.computeIfAbsent(integer(r[0]), ignored -> new ArrayList<>()).add(related(r, 1));
        return result;
    }

    private Licitacion withContratos(Licitacion x, List<ContratoRelacionado> related) {
        return new Licitacion(x.id(), x.numeroLicitacionId(), x.nombreLicitacion(), x.estado(), x.idEstadoLicitacion(),
                x.urlExpedienteDigital(), x.fechaPublicacion(), x.fechaCierre(), x.fechaAdjudicacion(),
                x.fechaResolucionAdjudicacion(), x.numeroResolucionAdjudicacion(), x.presupuestoEstimado(),
                x.montoAdjudicado(), x.idFuncionarioRegistro(), x.fechaRegistro(), x.idContrato(),
                x.numeroContrato(), x.idExpedienteOrigen(), related,x.habilitada());
    }

    private Licitacion licitacion(Object[] r) {
        return new Licitacion(integer(r[0]), string(r[1]), string(r[2]), string(r[4]), integer(r[3]), string(r[5]),
                date(r[6]), date(r[7]), date(r[8]), date(r[9]), string(r[10]), decimal(r[11]), decimal(r[12]),
                integer(r[13]), instant(r[14]), integer(r[15]), string(r[16]), nullableLong(r[17]), List.of(),bool(r[18]));
    }

    public int crearLicitacion(LicitacionRequest x, int actor) {
        LicitacionEntity entity = new LicitacionEntity(actor, x.numeroLicitacionId(), x.nombreLicitacion(),
                x.urlExpedienteDigital(), estados.getReferenceById(x.idEstadoLicitacion()), x.fechaPublicacion(),
                x.fechaCierre(), x.fechaAdjudicacion(), x.fechaResolucionAdjudicacion(),
                x.numeroResolucionAdjudicacion(), x.presupuestoEstimado(), x.montoAdjudicado());
        return licitaciones.saveAndFlush(entity).getId();
    }

    public int asociarLicitacionExpediente(int id, long expedienteId) {
        LicitacionEntity entity = licitaciones.findById(id).orElse(null);
        if (entity == null) return 0;
        entity.asociarExpediente(expedienteId);
        licitaciones.saveAndFlush(entity);
        return 1;
    }

    public int editarLicitacion(int id, LicitacionRequest x) {
        LicitacionEntity entity = licitaciones.findById(id).orElse(null);
        if (entity == null) return 0;
        entity.actualizar(x.numeroLicitacionId(), x.nombreLicitacion(), x.urlExpedienteDigital(),
                estados.getReferenceById(x.idEstadoLicitacion()), x.fechaPublicacion(), x.fechaCierre(),
                x.fechaAdjudicacion(), x.fechaResolucionAdjudicacion(), x.numeroResolucionAdjudicacion(),
                x.presupuestoEstimado(), x.montoAdjudicado());
        licitaciones.saveAndFlush(entity);
        return 1;
    }
    public int habilitarLicitacion(int id,boolean habilitada){LicitacionEntity entity=licitaciones.findById(id).orElse(null);if(entity==null)return 0;entity.setHabilitada(habilitada);licitaciones.saveAndFlush(entity);return 1;}

    private static final String CONTRATO_FROM = """
            FROM public.contrato c JOIN public.cat_tipo_contrato t ON t.id_tipo_contrato=c.id_tipo_contrato
            JOIN public.proveedor p ON p.id_proveedor=c.id_proveedor LEFT JOIN public.licitacion l ON l.id_licitacion=c.id_licitacion
            LEFT JOIN public.contrato o ON o.id_contrato=c.id_contrato_origen
            """;
    private static final String CONTRATO_FILTERS = """
            WHERE c.habilitada=:habilitada AND (CAST(:proveedor AS integer) IS NULL OR c.id_proveedor=:proveedor)
              AND (CAST(:tipo AS integer) IS NULL OR c.id_tipo_contrato=:tipo)
              AND (CAST(:estado AS text) IS NULL OR c.estado_contrato::text=:estado)
              AND (CAST(:licitacion AS integer) IS NULL OR c.id_licitacion=:licitacion)
              AND (CAST(:q AS text) IS NULL OR c.numero_contrato ILIKE '%'||:q||'%'
                   OR c.nombre_contrato ILIKE '%'||:q||'%' OR p.razon_social ILIKE '%'||:q||'%'
                   OR p.rut_proveedor ILIKE '%'||:q||'%')
            """;
    private static final String CONTRATO_SELECT = """
            SELECT c.id_contrato,c.numero_contrato,c.nombre_contrato,c.id_tipo_contrato,t.nombre_tipo,c.id_proveedor,
                   p.rut_proveedor,p.razon_social,p.contacto_email,c.monto_total,c.fecha_inicio,c.fecha_termino,
                   c.id_licitacion,l.numero_licitacion_id,l.nombre_licitacion,c.id_contrato_origen,o.numero_contrato,
                   c.tipo_relacion_origen,c.permite_renovacion,c.dias_alerta_contrato,c.estado_contrato::text,
                   c.id_funcionario_ti_registro,c.fecha_registro,
                   COALESCE(c.id_expediente_origen,o.id_expediente_origen,l.id_expediente_origen),c.habilitada
            """ + CONTRATO_FROM;

    @Transactional(readOnly = true)
    public long contarContratos(String q, Integer proveedor, Integer tipo, String estado, Integer licitacionId) {
        return contarContratos(q,proveedor,tipo,estado,licitacionId,true);
    }
    @Transactional(readOnly = true)
    public long contarContratos(String q, Integer proveedor, Integer tipo, String estado, Integer licitacionId,Boolean habilitada) {
        var query = entityManager.createNativeQuery("SELECT COUNT(*) " + CONTRATO_FROM + CONTRATO_FILTERS);
        filtrosContrato(query, q, proveedor, tipo, estado, licitacionId,habilitada);
        return number(query.getSingleResult());
    }

    @Transactional(readOnly = true)
    public List<Contrato> listarContratos(String q, Integer proveedor, Integer tipo, String estado, Integer licitacionId, int limit, int offset) {
        return listarContratos(q,proveedor,tipo,estado,licitacionId,true,limit,offset);
    }
    @Transactional(readOnly = true)
    public List<Contrato> listarContratos(String q, Integer proveedor, Integer tipo, String estado, Integer licitacionId,Boolean habilitada, int limit, int offset) {
        var query = entityManager.createNativeQuery(CONTRATO_SELECT + CONTRATO_FILTERS
                + " ORDER BY c.fecha_termino,c.id_contrato DESC LIMIT :limit OFFSET :offset");
        filtrosContrato(query, q, proveedor, tipo, estado, licitacionId,habilitada);
        @SuppressWarnings("unchecked") List<Object[]> rows = query.setParameter("limit", limit).setParameter("offset", offset).getResultList();
        return rows.stream().map(this::contrato).toList();
    }

    @Transactional(readOnly = true)
    public Contrato obtenerContrato(int id) {
        @SuppressWarnings("unchecked") List<Object[]> rows = entityManager.createNativeQuery(CONTRATO_SELECT + " WHERE c.id_contrato=:id")
                .setParameter("id", id).getResultList();
        if (rows.isEmpty()) return null;
        Contrato x = contrato(rows.getFirst());
        return withPosteriores(x, contratosPosteriores(id));
    }

    private void filtrosContrato(jakarta.persistence.Query query, String q, Integer proveedor, Integer tipo, String estado, Integer licitacion,Boolean habilitada) {
        query.setParameter("q", q).setParameter("proveedor", proveedor).setParameter("tipo", tipo)
                .setParameter("estado", estado).setParameter("licitacion", licitacion).setParameter("habilitada",habilitada);
    }

    private Contrato contrato(Object[] r) {
        return new Contrato(integer(r[0]), string(r[1]), string(r[2]), integer(r[3]), string(r[4]), integer(r[5]),
                string(r[6]), string(r[7]), string(r[8]), decimal(r[9]), date(r[10]), date(r[11]), integer(r[12]),
                string(r[13]), string(r[14]), integer(r[15]), string(r[16]), string(r[17]), bool(r[18]), integer(r[19]),
                string(r[20]), integer(r[21]), instant(r[22]), List.of(), nullableLong(r[23]),bool(r[24]));
    }

    private Contrato withPosteriores(Contrato x, List<ContratoRelacionado> posteriores) {
        return new Contrato(x.id(), x.numeroContrato(), x.nombreContrato(), x.idTipoContrato(), x.tipoContrato(),
                x.idProveedor(), x.rutProveedor(), x.razonSocialProveedor(), x.correoProveedor(), x.montoTotal(),
                x.fechaInicio(), x.fechaTermino(), x.idLicitacion(), x.numeroLicitacionId(), x.nombreLicitacion(),
                x.idContratoOrigen(), x.numeroContratoOrigen(), x.tipoRelacionOrigen(), x.permiteRenovacion(),
                x.diasAlertaContrato(), x.estadoContrato(), x.idFuncionarioRegistro(), x.fechaRegistro(), posteriores,
                x.idExpedienteOrigen(),x.habilitada());
    }

    @Transactional(readOnly = true)
    public List<ContratoRelacionado> contratosPosteriores(int id) {
        return contratos.findByContratoOrigen_IdOrderByFechaInicioAscIdAsc(id).stream()
                .map(c -> new ContratoRelacionado(c.getId(), c.getNumeroContrato(), c.getNombreContrato(),
                        c.getFechaInicio(), c.getFechaTermino(), c.getEstado().value())).toList();
    }

    public int crearContrato(ContratoRequest x, int actor) {
        ContratoEntity entity = new ContratoEntity(referenceContrato(x.idContratoOrigen()), x.tipoRelacionOrigen(),
                referenceLicitacion(x.idLicitacion()), proveedores.getReferenceById(x.idProveedor()), actor,
                x.numeroContrato(), x.nombreContrato(), tiposContrato.getReferenceById(x.idTipoContrato()),
                x.montoTotal(), x.fechaInicio(), x.fechaTermino(), Boolean.TRUE.equals(x.permiteRenovacion()),
                x.estadoContrato() == null ? "En Ejecucion" : x.estadoContrato(),
                x.diasAlertaContrato() == null ? 60 : x.diasAlertaContrato());
        return contratos.saveAndFlush(entity).getId();
    }

    private ContratoEntity referenceContrato(Integer id) { return id == null ? null : contratos.getReferenceById(id); }
    private LicitacionEntity referenceLicitacion(Integer id) { return id == null ? null : licitaciones.getReferenceById(id); }

    public int asociarContratoExpediente(int id, long expedienteId) {
        ContratoEntity entity = contratos.findById(id).orElse(null);
        if (entity == null) return 0;
        Object url = entityManager.createNativeQuery("SELECT url_expediente FROM public.expediente_licitacion WHERE id_expediente=:id")
                .setParameter("id", expedienteId).getResultStream().findFirst().orElse(null);
        entity.asociarExpediente(expedienteId, string(url));
        contratos.saveAndFlush(entity);
        return 1;
    }

    public int editarContrato(int id, ContratoRequest x) {
        ContratoEntity entity = contratos.findById(id).orElse(null);
        if (entity == null) return 0;
        entity.actualizar(referenceContrato(x.idContratoOrigen()), x.tipoRelacionOrigen(), referenceLicitacion(x.idLicitacion()),
                proveedores.getReferenceById(x.idProveedor()), x.numeroContrato(), x.nombreContrato(),
                tiposContrato.getReferenceById(x.idTipoContrato()), x.montoTotal(), x.fechaInicio(), x.fechaTermino(),
                Boolean.TRUE.equals(x.permiteRenovacion()), x.estadoContrato(), x.diasAlertaContrato());
        contratos.saveAndFlush(entity);
        return 1;
    }
    public int habilitarContrato(int id,boolean habilitada){ContratoEntity entity=contratos.findById(id).orElse(null);if(entity==null)return 0;entity.setHabilitada(habilitada);contratos.saveAndFlush(entity);return 1;}

    @Transactional(readOnly = true)
    public List<Garantia> listarGarantias(int contratoId) {return listarGarantias(contratoId,true);}
    public List<Garantia> listarGarantias(int contratoId,boolean habilitada) {
        @SuppressWarnings("unchecked") List<Object[]> rows = entityManager.createNativeQuery("""
                SELECT id_garantia,id_contrato,tipo_garantia::text,otro_instrumento,codigo_documento,banco_emisor,
                       monto_garantizado,fecha_vencimiento,dias_alerta_garantia,estado_garantia::text,
                       (fecha_vencimiento-((CURRENT_TIMESTAMP AT TIME ZONE 'America/Santiago')::date)) dias_restantes,habilitada
                FROM public.boleta_garantia WHERE id_contrato=:id AND habilitada=:habilitada ORDER BY fecha_vencimiento,id_garantia
                """).setParameter("id", contratoId).setParameter("habilitada",habilitada).getResultList();
        return rows.stream().map(this::garantia).toList();
    }

    @Transactional(readOnly = true)
    public Garantia obtenerGarantia(int id) {
        @SuppressWarnings("unchecked") List<Object[]> rows = entityManager.createNativeQuery("""
                SELECT id_garantia,id_contrato,tipo_garantia::text,otro_instrumento,codigo_documento,banco_emisor,
                       monto_garantizado,fecha_vencimiento,dias_alerta_garantia,estado_garantia::text,
                       (fecha_vencimiento-((CURRENT_TIMESTAMP AT TIME ZONE 'America/Santiago')::date)) dias_restantes,habilitada
                FROM public.boleta_garantia WHERE id_garantia=:id
                """).setParameter("id", id).getResultList();
        return rows.isEmpty() ? null : garantia(rows.getFirst());
    }

    private Garantia garantia(Object[] r) {
        return new Garantia(integer(r[0]), integer(r[1]), string(r[2]), string(r[3]), string(r[4]), string(r[5]),
                decimal(r[6]), date(r[7]), integer(r[8]), string(r[9]), number(r[10]),bool(r[11]));
    }
    public int habilitarGarantia(int id,boolean habilitada){GarantiaEntity entity=garantias.findById(id).orElse(null);if(entity==null)return 0;entity.setHabilitada(habilitada);garantias.saveAndFlush(entity);return 1;}

    public int crearGarantia(int contratoId, GarantiaRequest x) {
        GarantiaEntity entity = new GarantiaEntity(contratos.getReferenceById(contratoId), x.tipoGarantia(),
                x.otroInstrumento(), x.codigoDocumento(), x.entidadEmisora(), x.montoGarantizado(),
                x.fechaVencimiento(), x.diasAlertaGarantia(), x.estadoGarantia());
        return garantias.saveAndFlush(entity).getId();
    }

    public int editarGarantia(int id, GarantiaRequest x) {
        GarantiaEntity entity = garantias.findById(id).orElse(null);
        if (entity == null) return 0;
        entity.actualizar(x.tipoGarantia(), x.otroInstrumento(), x.codigoDocumento(), x.entidadEmisora(),
                x.montoGarantizado(), x.fechaVencimiento(), x.diasAlertaGarantia(), x.estadoGarantia());
        garantias.saveAndFlush(entity);
        return 1;
    }

    public int sincronizarEstadosGarantia() {
        return entityManager.createNativeQuery("""
                UPDATE public.boleta_garantia SET estado_garantia=CASE
                  WHEN fecha_vencimiento < (CURRENT_TIMESTAMP AT TIME ZONE 'America/Santiago')::date
                    THEN 'Vencida'::public.garantia_estado
                  ELSE 'Vigente'::public.garantia_estado END
                WHERE estado_garantia::text IN ('Vigente','Por Vencer','Vencida')
                  AND estado_garantia::text IS DISTINCT FROM CASE
                    WHEN fecha_vencimiento < (CURRENT_TIMESTAMP AT TIME ZONE 'America/Santiago')::date THEN 'Vencida'
                    ELSE 'Vigente' END
                """).executeUpdate();
    }

    private List<String> scalarStrings(String sql) {
        @SuppressWarnings("unchecked") List<Object> values = entityManager.createNativeQuery(sql).getResultList();
        return values.stream().map(Modulo3Repository::string).toList();
    }

    private static ContratoRelacionado related(Object[] r, int start) {
        return new ContratoRelacionado(integer(r[start]), string(r[start + 1]), string(r[start + 2]),
                date(r[start + 3]), date(r[start + 4]), string(r[start + 5]));
    }
    private static String string(Object value) { return value == null ? null : value.toString(); }
    private static Integer integer(Object value) { return value == null ? null : ((Number) value).intValue(); }
    private static Long nullableLong(Object value) { return value == null ? null : ((Number) value).longValue(); }
    private static long number(Object value) { return value == null ? 0L : ((Number) value).longValue(); }
    private static BigDecimal decimal(Object value) { return value == null ? null : value instanceof BigDecimal b ? b : new BigDecimal(value.toString()); }
    private static Boolean bool(Object value) { return value == null ? null : (Boolean) value; }
    private static LocalDate date(Object value) {
        if (value == null) return null;
        if (value instanceof LocalDate d) return d;
        return LocalDate.parse(value.toString());
    }
    private static Instant instant(Object value) {
        if (value == null) return null;
        if (value instanceof Instant i) return i;
        if (value instanceof OffsetDateTime o) return o.toInstant();
        if (value instanceof LocalDateTime d) return d.toInstant(java.time.ZoneOffset.UTC);
        return OffsetDateTime.parse(value.toString()).toInstant();
    }
}
