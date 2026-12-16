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
import cl.gorearaucania.dti.modules.activo.entity.ActivoEnums.TipoMovimiento;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "historial_activo", schema = "public")
public class HistorialActivoEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_historial_activo") private Integer id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_activo", nullable = false) private ActivoInventarioEntity activo;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_funcionario") private FuncionarioEntity funcionario;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_funcionario_ti_registro", nullable = false) private FuncionarioEntity registradoPor;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_bodega") private UbicacionBodegaEntity bodega;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_asignacion") private AsignacionActivoEntity asignacion;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_correccion") private SolicitudCorreccionEntity correccion;
    @Enumerated(EnumType.STRING) @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "tipo_movimiento", nullable = false, columnDefinition = "activo_tipo_movimiento") private TipoMovimiento tipoMovimiento;
    @Column(name = "fecha_movimiento", nullable = false, insertable = false, updatable = false) private OffsetDateTime fechaMovimiento;
    @Column(name = "observacion", columnDefinition = "text") private String observacion;
    protected HistorialActivoEntity() {}
    public Integer getId() { return id; }
    public ActivoInventarioEntity getActivo() { return activo; }
    public OffsetDateTime getFechaMovimiento() { return fechaMovimiento; }
}
