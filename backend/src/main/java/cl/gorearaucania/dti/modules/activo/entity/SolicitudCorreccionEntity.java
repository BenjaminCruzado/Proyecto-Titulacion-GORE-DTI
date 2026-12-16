package cl.gorearaucania.dti.modules.activo.entity;

import cl.gorearaucania.dti.modules.funcionario.entity.FuncionarioEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.time.OffsetDateTime;
import cl.gorearaucania.dti.modules.activo.entity.ActivoEnums.EstadoCorreccion;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "solicitud_correccion", schema = "public")
public class SolicitudCorreccionEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_correccion") private Integer id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_asignacion", nullable = false) private AsignacionActivoEntity asignacion;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_funcionario_solicita", nullable = false) private FuncionarioEntity solicitante;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_funcionario_aprueba") private FuncionarioEntity aprobador;
    @Enumerated(EnumType.STRING) @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "estado_solicitud", nullable = false, columnDefinition = "correccion_estado") private EstadoCorreccion estado;
    @Column(name = "fecha_solicitud", nullable = false, insertable = false, updatable = false) private OffsetDateTime fechaSolicitud;
    @Column(name = "fecha_respuesta") private OffsetDateTime fechaRespuesta;
    @Column(name = "motivo_correccion", nullable = false, columnDefinition = "text") private String motivo;
    protected SolicitudCorreccionEntity() {}
    public Integer getId() { return id; }
    public AsignacionActivoEntity getAsignacion() { return asignacion; }
    public EstadoCorreccion getEstado() { return estado; }
    public OffsetDateTime getFechaSolicitud() { return fechaSolicitud; }
}
