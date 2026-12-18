package cl.gorearaucania.dti.modules.licencia.repository;

import cl.gorearaucania.dti.modules.funcionario.entity.FuncionarioEntity;
import cl.gorearaucania.dti.modules.licencia.dto.LicenciaDtos.EventoHistorialDto;
import cl.gorearaucania.dti.modules.licencia.dto.LicenciaDtos.LicenciaDto;
import cl.gorearaucania.dti.modules.licencia.dto.LicenciaDtos.ProveedorDto;
import cl.gorearaucania.dti.modules.licencia.entity.HistorialLicenciaEntity;
import cl.gorearaucania.dti.modules.licencia.entity.LicenciaSuscripcionEntity;
import cl.gorearaucania.dti.modules.licencia.entity.ProveedorLicenciaEntity;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import java.time.LocalDate;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Repository;

/** Persistence adapter for the Licenses module. All database access is through JPA. */
@Repository
public class LicenciaRepository {
    private static final String CALCULADAS = """
            WITH base AS (
                SELECT l.id_licencia,l.nombre_software,l.tipo_licencia,l.cantidad_total,
                       l.fecha_inicio,l.fecha_vencimiento,l.dias_alerta_previa,l.activa,
                       p.id_proveedor,p.rut_proveedor,p.razon_social,p.contacto_email,
                       l.fecha_vencimiento - CAST(:hoy AS date) AS dias_restantes
                FROM public.licencia_suscripcion l
                JOIN public.proveedor p ON p.id_proveedor=l.id_proveedor
            ), calculadas AS (
                SELECT base.*,
                       CASE WHEN dias_restantes < 0 THEN 'Vencida'
                            WHEN dias_restantes < 14 THEN 'Alerta <14'
                            WHEN dias_restantes <= dias_alerta_previa THEN 'Por Vencer'
                            ELSE 'Vigente' END AS estado_calculado
                FROM base
            )
            """;

    private final EntityManager entityManager;
    private final ProveedorLicenciaJpaRepository proveedores;
    private final LicenciaSuscripcionJpaRepository licencias;
    private final HistorialLicenciaJpaRepository historiales;

    public LicenciaRepository(EntityManager entityManager,
                              ProveedorLicenciaJpaRepository proveedores,
                              LicenciaSuscripcionJpaRepository licencias,
                              HistorialLicenciaJpaRepository historiales) {
        this.entityManager = entityManager;
        this.proveedores = proveedores;
        this.licencias = licencias;
        this.historiales = historiales;
    }

    public long contar(String q, String software, Integer proveedorId, String tipo, String estado,
                       LocalDate hoy, boolean activa) {
        Query query = entityManager.createNativeQuery(CALCULADAS + " SELECT COUNT(*) FROM calculadas "
                + filtros(q, software, proveedorId, tipo, estado, activa));
        aplicarFiltros(query, q, software, proveedorId, tipo, estado, hoy, activa);
        return ((Number) query.getSingleResult()).longValue();
    }

    public List<LicenciaDto> listar(String q, String software, Integer proveedorId, String tipo,
                                    String estado, LocalDate hoy, boolean activa, int limit, long offset) {
        Query query = entityManager.createNativeQuery(CALCULADAS + " SELECT * FROM calculadas "
                + filtros(q, software, proveedorId, tipo, estado, activa)
                + " ORDER BY dias_restantes ASC, nombre_software ASC, id_licencia ASC");
        aplicarFiltros(query, q, software, proveedorId, tipo, estado, hoy, activa);
        query.setFirstResult(Math.toIntExact(offset));
        query.setMaxResults(limit);
        return mapLicencias(query.getResultList());
    }

    public LicenciaDto obtener(Integer id, LocalDate hoy) {
        Query query = entityManager.createNativeQuery(CALCULADAS + " SELECT * FROM calculadas WHERE id_licencia=:id");
        query.setParameter("hoy", hoy).setParameter("id", id);
        List<LicenciaDto> rows = mapLicencias(query.getResultList());
        return rows.isEmpty() ? null : rows.getFirst();
    }

    public List<LicenciaDto> alertas(LocalDate hoy, int limit, long offset) {
        Query query = entityManager.createNativeQuery(CALCULADAS + """
                SELECT * FROM calculadas WHERE activa=TRUE AND estado_calculado <> 'Vigente'
                ORDER BY CASE estado_calculado WHEN 'Vencida' THEN 0 ELSE 1 END,
                         dias_restantes, nombre_software
                """);
        query.setParameter("hoy", hoy).setFirstResult(Math.toIntExact(offset)).setMaxResults(limit);
        return mapLicencias(query.getResultList());
    }

    public long contarAlertas(LocalDate hoy) {
        Query query = entityManager.createNativeQuery(CALCULADAS + " SELECT COUNT(*) FROM calculadas "
                + "WHERE activa=TRUE AND estado_calculado <> 'Vigente'");
        query.setParameter("hoy", hoy);
        return ((Number) query.getSingleResult()).longValue();
    }

    public List<ProveedorDto> buscarProveedores(String q, int limit) {
        String term = q == null ? "" : q.trim();
        Query query = entityManager.createNativeQuery("""
                SELECT id_proveedor,rut_proveedor,razon_social,contacto_email
                FROM public.proveedor
                WHERE :term='' OR razon_social ILIKE :pattern OR rut_proveedor ILIKE :pattern
                ORDER BY razon_social,id_proveedor
                """);
        query.setParameter("term", term).setParameter("pattern", "%" + term + "%").setMaxResults(limit);
        return ((List<Object[]>) query.getResultList()).stream()
                .map(row -> new ProveedorDto(number(row[0]).intValue(), (String) row[1], (String) row[2], (String) row[3]))
                .toList();
    }

    public boolean existeProveedor(Integer id) { return id != null && proveedores.existsById(id); }
    public boolean rutExisteNormalizado(String rutNormalizado) { return proveedores.existsRutNormalizado(rutNormalizado); }

    public ProveedorDto crearProveedor(String rut, String razonSocial, String correo) {
        ProveedorLicenciaEntity entity = proveedores.saveAndFlush(new ProveedorLicenciaEntity(rut, razonSocial, correo));
        return proveedorDto(entity);
    }

    public Integer crear(String nombre, String tipo, Integer proveedorId, int cantidad,
                         LocalDate inicio, LocalDate vencimiento, int dias, String estado) {
        ProveedorLicenciaEntity proveedor = entityManager.getReference(ProveedorLicenciaEntity.class, proveedorId);
        LicenciaSuscripcionEntity licencia = new LicenciaSuscripcionEntity(proveedor, nombre, tipo, cantidad,
                inicio, vencimiento, dias, estado);
        licencias.saveAndFlush(licencia);
        return licencia.getIdLicencia();
    }

    public LicenciaLock bloquear(Integer id) {
        return licencias.findByIdForUpdate(id).map(LicenciaRepository::lock).orElse(null);
    }

    public List<LicenciaLock> bloquearTodas() {
        return licencias.findActiveForUpdate().stream().map(LicenciaRepository::lock).toList();
    }

    public int actualizar(Integer id, String nombre, String tipo, Integer proveedorId, int cantidad,
                          LocalDate inicio, LocalDate vencimiento, int dias, String estado) {
        LicenciaSuscripcionEntity entity = licencias.findById(id).orElse(null);
        if (entity == null) return 0;
        entity.actualizar(nombre, tipo, entityManager.getReference(ProveedorLicenciaEntity.class, proveedorId),
                cantidad, inicio, vencimiento, dias, estado);
        return 1;
    }

    public int actualizarEstado(Integer id, String estado) {
        return licencias.findById(id).map(entity -> { entity.actualizarEstado(estado); return 1; }).orElse(0);
    }

    public int inactivar(Integer id) {
        LicenciaSuscripcionEntity entity = licencias.findById(id).orElse(null);
        if (entity == null || !entity.isActiva()) return 0;
        entity.inactivar();
        return 1;
    }

    public int reactivar(Integer id, int cantidad, LocalDate inicio, LocalDate vencimiento, int dias, String estado) {
        LicenciaSuscripcionEntity entity = licencias.findById(id).orElse(null);
        if (entity == null || entity.isActiva()) return 0;
        entity.reactivar(cantidad, inicio, vencimiento, dias, estado);
        return 1;
    }

    public int actualizarDiasEstado(Integer id, int dias, String estado) {
        LicenciaSuscripcionEntity entity = licencias.findById(id).orElse(null);
        if (entity == null) return 0;
        entity.actualizarDiasYEstado(dias, estado);
        return 1;
    }

    public List<Integer> ids() { return licencias.findActiveIds(); }

    public void historial(Integer licenciaId, Integer actorId, String tipoEvento, String observacion) {
        LicenciaSuscripcionEntity licencia = entityManager.getReference(LicenciaSuscripcionEntity.class, licenciaId);
        FuncionarioEntity funcionario = actorId == null ? null : entityManager.getReference(FuncionarioEntity.class, actorId);
        historiales.save(new HistorialLicenciaEntity(licencia, funcionario,
                HistorialLicenciaEntity.TipoEvento.valueOf(tipoEvento), observacion));
    }

    public List<EventoHistorialDto> historial(Integer licenciaId, int limit, long offset) {
        Query query = entityManager.createNativeQuery("""
                SELECT h.id_historial_licencia,h.fecha_evento,h.tipo_evento::text,h.detalle_observacion,
                       h.id_funcionario_ti_registro,
                       NULLIF(CONCAT_WS(' ',f.primer_nombre,f.segundo_nombre,f.primer_apellido,f.segundo_apellido),'') funcionario
                FROM public.historial_licencia h
                LEFT JOIN public.funcionario f ON f.id_funcionario=h.id_funcionario_ti_registro
                WHERE h.id_licencia=:id
                ORDER BY h.fecha_evento DESC,h.id_historial_licencia DESC
                """);
        query.setParameter("id", licenciaId).setFirstResult(Math.toIntExact(offset)).setMaxResults(limit);
        List<EventoHistorialDto> result = new ArrayList<>();
        for (Object[] row : (List<Object[]>) query.getResultList()) {
            result.add(new EventoHistorialDto(number(row[0]).intValue(), fechaEvento(row[1]), (String) row[2],
                    (String) row[3], row[4] == null ? null : number(row[4]).intValue(), (String) row[5]));
        }
        return result;
    }

    public long contarHistorial(Integer licenciaId) { return historiales.countByLicencia_IdLicencia(licenciaId); }

    private static String filtros(String q, String software, Integer proveedorId, String tipo, String estado, boolean activa) {
        StringBuilder sql = new StringBuilder(" WHERE activa=").append(activa ? "TRUE" : "FALSE");
        if (q != null && !q.isBlank()) sql.append(" AND (translate(lower(nombre_software), 'áéíóúüñ', 'aeiouun') LIKE translate(lower(:q), 'áéíóúüñ', 'aeiouun')")
                .append(" OR translate(lower(tipo_licencia), 'áéíóúüñ', 'aeiouun') LIKE translate(lower(:q), 'áéíóúüñ', 'aeiouun')")
                .append(" OR translate(lower(razon_social), 'áéíóúüñ', 'aeiouun') LIKE translate(lower(:q), 'áéíóúüñ', 'aeiouun')")
                .append(" OR REPLACE(REPLACE(REPLACE(UPPER(rut_proveedor), '.', ''), '-', ''), ' ', '') LIKE ")
                .append("REPLACE(REPLACE(REPLACE(UPPER(:q), '.', ''), '-', ''), ' ', ''))");
        if (software != null && !software.isBlank()) sql.append(" AND translate(lower(nombre_software), 'áéíóúüñ', 'aeiouun') LIKE translate(lower(:software), 'áéíóúüñ', 'aeiouun')");
        if (proveedorId != null) sql.append(" AND id_proveedor=:proveedorId");
        if (tipo != null && !tipo.isBlank()) sql.append(" AND translate(lower(tipo_licencia), 'áéíóúüñ', 'aeiouun') LIKE translate(lower(:tipo), 'áéíóúüñ', 'aeiouun')");
        if (estado != null && !estado.isBlank()) sql.append(" AND estado_calculado=:estado");
        return sql.toString();
    }

    private static void aplicarFiltros(Query query, String q, String software, Integer proveedorId, String tipo,
                                       String estado, LocalDate hoy, boolean activa) {
        query.setParameter("hoy", hoy);
        if (q != null && !q.isBlank()) query.setParameter("q", "%" + q.trim() + "%");
        if (software != null && !software.isBlank()) query.setParameter("software", "%" + software.trim() + "%");
        if (proveedorId != null) query.setParameter("proveedorId", proveedorId);
        if (tipo != null && !tipo.isBlank()) query.setParameter("tipo", "%" + tipo.trim() + "%");
        if (estado != null && !estado.isBlank()) query.setParameter("estado", estado);
    }

    private List<LicenciaDto> mapLicencias(List<?> rows) {
        List<LicenciaDto> result = new ArrayList<>(rows.size());
        for (Object value : rows) {
            Object[] row = (Object[]) value;
            ProveedorDto proveedor = new ProveedorDto(number(row[8]).intValue(), (String) row[9], (String) row[10], (String) row[11]);
            result.add(new LicenciaDto(number(row[0]).intValue(), (String) row[1], (String) row[2], number(row[3]).intValue(),
                    (LocalDate) row[4], (LocalDate) row[5], number(row[6]).intValue(), number(row[12]).intValue(),
                    (String) row[13], (Boolean) row[7], proveedor));
        }
        return result;
    }

    private static LicenciaLock lock(LicenciaSuscripcionEntity entity) {
        return new LicenciaLock(entity.getIdLicencia(), entity.getProveedorId(), entity.getNombreSoftware(),
                entity.getTipoLicencia(), entity.getCantidadTotal(), entity.getFechaInicio(), entity.getFechaVencimiento(),
                entity.getDiasAlertaPrevia(), entity.getEstadoVigencia(), entity.isActiva());
    }

    private static ProveedorDto proveedorDto(ProveedorLicenciaEntity entity) {
        return new ProveedorDto(entity.getIdProveedor(), entity.getRutProveedor(), entity.getRazonSocial(), entity.getContactoEmail());
    }

    private static Number number(Object value) { return (Number) value; }

    private static OffsetDateTime fechaEvento(Object value) {
        if (value instanceof OffsetDateTime offset) return offset;
        if (value instanceof Instant instant) return instant.atOffset(java.time.ZoneOffset.UTC);
        throw new IllegalStateException("Tipo inesperado para fecha_evento: " + value);
    }

    public record LicenciaLock(Integer id, Integer proveedorId, String nombre, String tipo, Integer cantidad,
                               LocalDate inicio, LocalDate vencimiento, Integer dias, String estadoAlmacenado,
                               boolean activa) {}
}
