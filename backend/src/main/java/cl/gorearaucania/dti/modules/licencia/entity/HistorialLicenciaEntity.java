package cl.gorearaucania.dti.modules.licencia.entity;

import cl.gorearaucania.dti.modules.funcionario.entity.FuncionarioEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.OffsetDateTime;

@Entity
@Table(name = "historial_licencia", schema = "public")
public class HistorialLicenciaEntity {
    public enum TipoEvento { Creacion, Renovacion, Modificacion_Parametros, Alerta_Generada, Vencimiento_Automatico, Inactivacion, Reactivacion }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_historial_licencia")
    private Integer idHistorialLicencia;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_licencia", nullable = false)
    private LicenciaSuscripcionEntity licencia;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_funcionario_ti_registro")
    private FuncionarioEntity funcionarioTiRegistro;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "tipo_evento", nullable = false, columnDefinition = "licencia_tipo_evento")
    private TipoEvento tipoEvento;

    @Column(name = "fecha_evento", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime fechaEvento;

    @Column(name = "detalle_observacion", columnDefinition = "text")
    private String detalleObservacion;

    protected HistorialLicenciaEntity() {}

    public HistorialLicenciaEntity(LicenciaSuscripcionEntity licencia, FuncionarioEntity funcionario,
                                   TipoEvento tipoEvento, String detalleObservacion) {
        this.licencia = licencia;
        this.funcionarioTiRegistro = funcionario;
        this.tipoEvento = tipoEvento;
        this.detalleObservacion = detalleObservacion;
    }

    public Integer getIdHistorialLicencia() { return idHistorialLicencia; }
    public LicenciaSuscripcionEntity getLicencia() { return licencia; }
    public FuncionarioEntity getFuncionarioTiRegistro() { return funcionarioTiRegistro; }
    public TipoEvento getTipoEvento() { return tipoEvento; }
    public OffsetDateTime getFechaEvento() { return fechaEvento; }
    public String getDetalleObservacion() { return detalleObservacion; }
}
