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
import cl.gorearaucania.dti.modules.activo.entity.ActivoEnums.EstadoCustodia;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "asignacion_activo", schema = "public")
public class AsignacionActivoEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_asignacion") private Integer id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_funcionario", nullable = false) private FuncionarioEntity funcionario;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_activo", nullable = false) private ActivoInventarioEntity activo;
    @Column(name = "id_solicitud") private Integer idSolicitud;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_funcionario_ti_registro", nullable = false) private FuncionarioEntity registradoPor;
    @Enumerated(EnumType.STRING) @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "estado_custodia", nullable = false, columnDefinition = "asignacion_estado_custodia") private EstadoCustodia estadoCustodia;
    @Column(name = "fecha_entrega", nullable = false, insertable = false, updatable = false) private OffsetDateTime fechaEntrega;
    protected AsignacionActivoEntity() {}
    public Integer getId() { return id; }
    public FuncionarioEntity getFuncionario() { return funcionario; }
    public ActivoInventarioEntity getActivo() { return activo; }
    public EstadoCustodia getEstadoCustodia() { return estadoCustodia; }
    public OffsetDateTime getFechaEntrega() { return fechaEntrega; }
}
