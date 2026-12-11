package cl.gorearaucania.dti.modules.soporte.ticket;

import static cl.gorearaucania.dti.modules.soporte.ticket.SupportTicketDashboardDtos.*;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class SupportTicketDashboardRepository {
    private static final String ZONE = "America/Santiago";
    private final JdbcTemplate jdbc;

    public SupportTicketDashboardRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public Kpis kpis(OffsetDateTime from, OffsetDateTime until) {
        return jdbc.queryForObject("""
                SELECT COUNT(*) AS total_tickets,
                       COUNT(*) FILTER (WHERE t.estado_ticket='Nuevo') AS nuevos,
                       COUNT(*) FILTER (WHERE t.estado_ticket='En Progreso') AS en_progreso,
                       (SELECT COUNT(DISTINCT e.id_mensaje)
                        FROM public.ticket_mensaje_revision_evento e
                        JOIN public.ticket_mensaje m ON m.id_mensaje=e.id_mensaje AND m.direccion='ENTRANTE'
                        WHERE e.descarte_explicito IS TRUE AND e.id_funcionario IS NOT NULL
                          AND e.fecha_registro>=? AND e.fecha_registro<?) AS correos_descartados
                FROM public.ticket_soporte t
                WHERE t.fecha_ingreso>=? AND t.fecha_ingreso<?
                """,(rs,n)->new Kpis(rs.getLong("total_tickets"),rs.getLong("correos_descartados"),
                        rs.getLong("nuevos"),rs.getLong("en_progreso"),0,null,0),from,until,from,until);
    }

    public long resolvedCount(OffsetDateTime from, OffsetDateTime until) {
        return jdbc.queryForObject("""
                SELECT COUNT(*) FROM public.ticket_soporte t
                WHERE t.estado_ticket='Resuelto' AND t.fecha_resolucion>=? AND t.fecha_resolucion<?
                """, Long.class, from, until);
    }

    public Average overallResolutionAverage(OffsetDateTime from, OffsetDateTime until) {
        return jdbc.queryForObject("""
                SELECT COUNT(*) AS tickets,
                       AVG(EXTRACT(EPOCH FROM (t.fecha_resolucion-t.fecha_ingreso))/3600.0) AS horas
                FROM public.ticket_soporte t
                WHERE t.estado_ticket='Resuelto' AND t.fecha_resolucion>=? AND t.fecha_resolucion<?
                  AND t.fecha_resolucion>=t.fecha_ingreso
                """, (rs,n) -> average(rs), from, until);
    }

    public List<Distribution> categories(OffsetDateTime from, OffsetDateTime until) {
        return distributions("COALESCE(c.nombre_categoria,'Sin categoría')", from, until);
    }

    public List<Distribution> priorities(OffsetDateTime from, OffsetDateTime until) {
        return distributions("COALESCE(COALESCE(t.prioridad_operativa::text,s.prioridad::text),'Sin prioridad')", from, until);
    }

    private List<Distribution> distributions(String group, OffsetDateTime from, OffsetDateTime until) {
        // The grouping expression is selected only from the two fixed internal call sites above.
        String sql = """
                WITH grouped AS (
                    SELECT %s AS nombre, COUNT(*) AS cantidad
                    FROM public.ticket_soporte t
                    LEFT JOIN public.categoria_soporte c ON c.id_categoria=t.id_categoria
                    LEFT JOIN public.configuracion_sla s ON s.id_sla=t.id_sla
                    WHERE t.estado_ticket <> 'Descartado' AND t.fecha_ingreso>=? AND t.fecha_ingreso<?
                    GROUP BY 1
                )
                SELECT nombre,cantidad,CASE WHEN SUM(cantidad) OVER ()=0 THEN 0
                    ELSE ROUND(cantidad*100.0/SUM(cantidad) OVER (),1) END porcentaje
                FROM grouped ORDER BY cantidad DESC,nombre
                """.formatted(group);
        return jdbc.query(sql,(rs,n)->new Distribution(rs.getString("nombre"),rs.getLong("cantidad"),rs.getDouble("porcentaje")),from,until);
    }

    public List<TechnicianLoad> currentWorkload() {
        return jdbc.query("""
                SELECT CASE WHEN t.estado_ticket='En Progreso' THEN t.id_funcionario_ti_asignado ELSE NULL END AS id,
                       CASE WHEN t.estado_ticket='Nuevo' THEN 'Sin asignación'
                            WHEN t.id_funcionario_ti_asignado IS NULL THEN 'Sin técnico asignado'
                            ELSE COALESCE(NULLIF(BTRIM(CONCAT_WS(' ',f.primer_nombre,f.segundo_nombre,
                                  f.primer_apellido,f.segundo_apellido)),''),'Responsable no disponible') END AS nombre,
                       CASE WHEN t.estado_ticket='Nuevo' THEN 'SIN_ASIGNACION'
                            WHEN t.id_funcionario_ti_asignado IS NULL THEN 'SIN_TECNICO'
                            ELSE 'TECNICO' END AS tipo,
                       COUNT(DISTINCT t.id_ticket) AS cantidad
                FROM public.ticket_soporte t
                LEFT JOIN public.funcionario f ON f.id_funcionario=t.id_funcionario_ti_asignado
                WHERE t.estado_ticket IN ('Nuevo','En Progreso')
                GROUP BY 1,2,3
                ORDER BY cantidad DESC,nombre
                """,(rs,n)->new TechnicianLoad(nullableInt(rs,"id"),rs.getString("nombre"),rs.getLong("cantidad"),rs.getString("tipo")));
    }

    public List<TrendPoint> trend(LocalDate from, LocalDate to, Bucket bucket) {
        return jdbc.query("""
                WITH periods AS (
                    SELECT generate_series(
                        date_trunc(?, CAST(? AS timestamp)),
                        date_trunc(?, CAST(? AS timestamp)),
                        CAST(? AS interval))::date AS periodo
                ), created AS (
                    SELECT date_trunc(?, t.fecha_ingreso AT TIME ZONE 'America/Santiago')::date AS periodo,
                           COUNT(*) AS cantidad
                    FROM public.ticket_soporte t
                    WHERE t.fecha_ingreso>=? AND t.fecha_ingreso<?
                    GROUP BY 1
                ), resolved AS (
                    SELECT date_trunc(?, t.fecha_resolucion AT TIME ZONE 'America/Santiago')::date AS periodo,
                           COUNT(*) AS cantidad
                    FROM public.ticket_soporte t
                    WHERE t.estado_ticket='Resuelto' AND t.fecha_resolucion>=? AND t.fecha_resolucion<?
                    GROUP BY 1
                ), discarded AS (
                    SELECT date_trunc(?,e.fecha_registro AT TIME ZONE 'America/Santiago')::date AS periodo,
                           COUNT(DISTINCT e.id_mensaje) AS cantidad
                    FROM public.ticket_mensaje_revision_evento e
                    JOIN public.ticket_mensaje m ON m.id_mensaje=e.id_mensaje AND m.direccion='ENTRANTE'
                    WHERE e.descarte_explicito IS TRUE AND e.id_funcionario IS NOT NULL
                      AND e.fecha_registro>=? AND e.fecha_registro<?
                    GROUP BY 1
                )
                SELECT p.periodo,COALESCE(c.cantidad,0) AS creadas,COALESCE(r.cantidad,0) AS resueltas,
                       COALESCE(d.cantidad,0) AS descartados
                FROM periods p LEFT JOIN created c USING(periodo) LEFT JOIN resolved r USING(periodo)
                LEFT JOIN discarded d USING(periodo)
                ORDER BY p.periodo
                """,(rs,n)->new TrendPoint(rs.getObject("periodo",LocalDate.class),rs.getLong("creadas"),rs.getLong("resueltas"),rs.getLong("descartados")),
                bucket.trunc(),from,bucket.trunc(),to,bucket.interval(),bucket.trunc(),
                startOfDay(from),startOfDay(to.plusDays(1)),bucket.trunc(),startOfDay(from),startOfDay(to.plusDays(1)),
                bucket.trunc(),startOfDay(from),startOfDay(to.plusDays(1)));
    }

    public List<ResolutionAverage> resolutionByCategory(OffsetDateTime from, OffsetDateTime until) {
        return resolutionAverages("COALESCE(c.nombre_categoria,'Sin categoría')", from, until, false);
    }

    public List<ResolutionAverage> resolutionByPriority(OffsetDateTime from, OffsetDateTime until) {
        return resolutionAverages("COALESCE(COALESCE(t.prioridad_operativa::text,s.prioridad::text),'Sin prioridad')", from, until, false);
    }

    public List<ResolutionAverage> resolutionByOwner(OffsetDateTime from, OffsetDateTime until) {
        return jdbc.query("""
                WITH resolved AS (
                    SELECT t.id_ticket,t.fecha_resolucion,r.id_funcionario_responsable,
                           r.fecha_asignacion_responsable
                    FROM public.ticket_soporte t
                    LEFT JOIN LATERAL (
                        SELECT b.id_funcionario_responsable,b.fecha_asignacion_responsable
                        FROM public.bitacora_ticket b
                        WHERE b.id_ticket=t.id_ticket AND b.tipo_evento='Resolucion'::public.ticket_evento
                        ORDER BY b.fecha_registro DESC,b.id_bitacora DESC LIMIT 1
                    ) r ON TRUE
                    WHERE t.estado_ticket='Resuelto' AND t.fecha_resolucion>=? AND t.fecha_resolucion<?
                )
                SELECT COALESCE(NULLIF(BTRIM(CONCAT_WS(' ',owner.primer_nombre,owner.segundo_nombre,
                                  owner.primer_apellido,owner.segundo_apellido)),''),'Responsable no disponible') AS nombre,
                       COUNT(*) AS tickets,
                       AVG(EXTRACT(EPOCH FROM (r.fecha_resolucion-r.fecha_asignacion_responsable))/3600.0)
                           FILTER (WHERE r.fecha_asignacion_responsable IS NOT NULL
                                   AND r.fecha_resolucion>=r.fecha_asignacion_responsable) AS horas,
                       COUNT(*) FILTER (WHERE r.fecha_asignacion_responsable IS NULL
                                          OR r.fecha_resolucion<r.fecha_asignacion_responsable) AS sin_fecha
                FROM resolved r
                LEFT JOIN public.funcionario owner ON owner.id_funcionario=r.id_funcionario_responsable
                GROUP BY r.id_funcionario_responsable,owner.primer_nombre,owner.segundo_nombre,
                         owner.primer_apellido,owner.segundo_apellido
                ORDER BY horas DESC NULLS LAST,nombre
                """,(rs,n)->{
                    Average average=average(rs);
                    return new ResolutionAverage(rs.getString("nombre"),average.count(),average.hours(),rs.getLong("sin_fecha"));
                },from,until);
    }

    private List<ResolutionAverage> resolutionAverages(String group, OffsetDateTime from, OffsetDateTime until, boolean withOwner) {
        String ownerJoin = withOwner ? """
                LEFT JOIN LATERAL (
                    SELECT b.id_funcionario_ti_registro
                    FROM public.bitacora_ticket b
                    WHERE b.id_ticket=t.id_ticket AND b.tipo_evento='Resolucion'::public.ticket_evento
                    ORDER BY b.fecha_registro DESC,b.id_bitacora DESC LIMIT 1
                ) last_resolution ON TRUE
                LEFT JOIN public.funcionario owner ON owner.id_funcionario=last_resolution.id_funcionario_ti_registro
                """ : "";
        String sql = """
                SELECT %s AS nombre,COUNT(*) AS tickets,
                       AVG(EXTRACT(EPOCH FROM (t.fecha_resolucion-t.fecha_ingreso))/3600.0) AS horas
                FROM public.ticket_soporte t
                LEFT JOIN public.categoria_soporte c ON c.id_categoria=t.id_categoria
                LEFT JOIN public.configuracion_sla s ON s.id_sla=t.id_sla
                %s
                WHERE t.estado_ticket='Resuelto' AND t.fecha_resolucion>=? AND t.fecha_resolucion<?
                  AND t.fecha_resolucion>=t.fecha_ingreso
                GROUP BY 1 ORDER BY horas DESC NULLS LAST,nombre
                """.formatted(group,ownerJoin);
        return jdbc.query(sql,(rs,n)->{Average a=average(rs);return new ResolutionAverage(rs.getString("nombre"),a.count(),a.hours(),0);},from,until);
    }

    private static Average average(ResultSet rs) throws SQLException {
        double value=rs.getDouble("horas");Double hours=rs.wasNull()?null:value;
        return new Average(rs.getLong("tickets"),hours);
    }
    private static Integer nullableInt(ResultSet rs,String column) throws SQLException {int value=rs.getInt(column);return rs.wasNull()?null:value;}
    private static OffsetDateTime startOfDay(LocalDate value) {return value.atStartOfDay(java.time.ZoneId.of(ZONE)).toOffsetDateTime();}

    public record Average(long count,Double hours) {}
    public enum Bucket {
        DAY("day","1 day"), WEEK("week","1 week"), MONTH("month","1 month");
        private final String trunc;private final String interval;
        Bucket(String trunc,String interval){this.trunc=trunc;this.interval=interval;}
        public String trunc(){return trunc;} public String interval(){return interval;}
    }
}
