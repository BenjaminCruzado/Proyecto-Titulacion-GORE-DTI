package cl.gorearaucania.dti.modules.solicitud.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Read-only mapping for request JSON. Janis payload and DTI preparation remain separate JSONB values. */
@Entity
@Immutable
@Table(name = "solicitud_ficha", schema = "public")
public class SolicitudFichaEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_solicitud") private Integer id;
    @Column(name = "id_ticket", unique = true) private Integer ticketId;
    @Column(name = "codigo_solicitud", nullable = false, unique = true, length = 50) private String codigo;
    @Column(name = "tipo_solicitud", nullable = false, insertable = false, updatable = false) private String tipo;
    @JdbcTypeCode(SqlTypes.JSON) @Column(name = "datos_json_recibidos", nullable = false, columnDefinition = "jsonb") private String datosRecibidos;
    @Column(name = "estado_solicitud", nullable = false, insertable = false, updatable = false) private String estado;
    @Column(name = "fecha_recepcion", nullable = false) private OffsetDateTime fechaRecepcion;
    @JdbcTypeCode(SqlTypes.JSON) @Column(name = "datos_json_preparacion", columnDefinition = "jsonb") private String datosPreparacion;

    protected SolicitudFichaEntity() {}
    public Integer getId() { return id; }
    public Integer getTicketId() { return ticketId; }
    public String getCodigo() { return codigo; }
    public String getTipo() { return tipo; }
    public String getDatosRecibidos() { return datosRecibidos; }
    public String getEstado() { return estado; }
    public OffsetDateTime getFechaRecepcion() { return fechaRecepcion; }
    public String getDatosPreparacion() { return datosPreparacion; }
}