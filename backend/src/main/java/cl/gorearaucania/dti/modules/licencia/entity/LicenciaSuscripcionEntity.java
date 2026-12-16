package cl.gorearaucania.dti.modules.licencia.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumeratedValue;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.EnumType;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.LocalDate;

@Entity
@Table(name = "licencia_suscripcion", schema = "public")
public class LicenciaSuscripcionEntity {
    public enum EstadoVigencia {
        Vigente("Vigente"), Por_Vencer("Por Vencer"), Vencida("Vencida");

        @EnumeratedValue
        private final String valor;

        EstadoVigencia(String valor) { this.valor = valor; }
        public String valor() { return valor; }
        public static EstadoVigencia desdeValor(String valor) {
            for (EstadoVigencia estado : values()) if (estado.valor.equals(valor)) return estado;
            throw new IllegalArgumentException("Estado de vigencia desconocido: " + valor);
        }
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_licencia")
    private Integer idLicencia;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_proveedor", nullable = false)
    private ProveedorLicenciaEntity proveedor;

    @Column(name = "id_proveedor", insertable = false, updatable = false)
    private Integer proveedorId;

    @Column(name = "nombre_software", nullable = false, length = 150)
    private String nombreSoftware;

    @Column(name = "tipo_licencia", nullable = false, length = 50)
    private String tipoLicencia;

    @Column(name = "cantidad_total", nullable = false)
    private Integer cantidadTotal;

    @Column(name = "fecha_inicio", nullable = false)
    private LocalDate fechaInicio;

    @Column(name = "fecha_vencimiento", nullable = false)
    private LocalDate fechaVencimiento;

    @Column(name = "dias_alerta_previa", nullable = false)
    private Integer diasAlertaPrevia;

    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "estado_vigencia", nullable = false, columnDefinition = "licencia_estado_vigencia")
    @Enumerated(EnumType.STRING)
    private EstadoVigencia estadoVigencia;

    @Column(name = "activa", nullable = false)
    private boolean activa = true;

    protected LicenciaSuscripcionEntity() {}

    public LicenciaSuscripcionEntity(ProveedorLicenciaEntity proveedor, String nombreSoftware, String tipoLicencia,
                                     Integer cantidadTotal, LocalDate fechaInicio, LocalDate fechaVencimiento,
                                     Integer diasAlertaPrevia, String estadoVigencia) {
        this.proveedor = proveedor;
        this.nombreSoftware = nombreSoftware;
        this.tipoLicencia = tipoLicencia;
        this.cantidadTotal = cantidadTotal;
        this.fechaInicio = fechaInicio;
        this.fechaVencimiento = fechaVencimiento;
        this.diasAlertaPrevia = diasAlertaPrevia;
        this.estadoVigencia = EstadoVigencia.desdeValor(estadoVigencia);
    }

    public void actualizar(String nombreSoftware, String tipoLicencia, ProveedorLicenciaEntity proveedor,
                           Integer cantidadTotal, LocalDate fechaInicio, LocalDate fechaVencimiento,
                           Integer diasAlertaPrevia, String estadoVigencia) {
        this.nombreSoftware = nombreSoftware;
        this.tipoLicencia = tipoLicencia;
        this.proveedor = proveedor;
        this.cantidadTotal = cantidadTotal;
        this.fechaInicio = fechaInicio;
        this.fechaVencimiento = fechaVencimiento;
        this.diasAlertaPrevia = diasAlertaPrevia;
        this.estadoVigencia = EstadoVigencia.desdeValor(estadoVigencia);
    }

    public void actualizarEstado(String estado) { this.estadoVigencia = EstadoVigencia.desdeValor(estado); }
    public void inactivar() { this.activa = false; }
    public void reactivar(Integer cantidad, LocalDate inicio, LocalDate vencimiento, Integer dias, String estado) {
        this.activa = true;
        this.cantidadTotal = cantidad;
        this.fechaInicio = inicio;
        this.fechaVencimiento = vencimiento;
        this.diasAlertaPrevia = dias;
        this.estadoVigencia = EstadoVigencia.desdeValor(estado);
    }
    public void actualizarDiasYEstado(Integer dias, String estado) {
        this.diasAlertaPrevia = dias;
        this.estadoVigencia = EstadoVigencia.desdeValor(estado);
    }

    public Integer getIdLicencia() { return idLicencia; }
    public ProveedorLicenciaEntity getProveedor() { return proveedor; }
    public Integer getProveedorId() { return proveedorId; }
    public String getNombreSoftware() { return nombreSoftware; }
    public String getTipoLicencia() { return tipoLicencia; }
    public Integer getCantidadTotal() { return cantidadTotal; }
    public LocalDate getFechaInicio() { return fechaInicio; }
    public LocalDate getFechaVencimiento() { return fechaVencimiento; }
    public Integer getDiasAlertaPrevia() { return diasAlertaPrevia; }
    public String getEstadoVigencia() { return estadoVigencia.valor(); }
    public boolean isActiva() { return activa; }
}
