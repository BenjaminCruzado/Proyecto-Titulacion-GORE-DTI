package cl.gorearaucania.dti.modules.contrato.entity;

import cl.gorearaucania.dti.modules.licencia.entity.ProveedorLicenciaEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.EnumeratedValue;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "contrato", schema = "public")
public class ContratoEntity {
    public enum Estado {
        EN_FIRMA("En Firma"), EN_EJECUCION("En Ejecucion"), EN_PROCESO_RENOVACION("En Proceso Renovacion"),
        RENOVADO("Renovado"), FINALIZADO("Finalizado"), RESCINDIDO("Rescindido");
        @EnumeratedValue private final String value;
        Estado(String value) { this.value = value; }
        public String value() { return value; }
        public static Estado from(String value) {
            for (Estado item : values()) if (item.value.equals(value)) return item;
            throw new IllegalArgumentException("Estado de contrato desconocido: " + value);
        }
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_contrato")
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_contrato_origen")
    private ContratoEntity contratoOrigen;
    @Column(name = "tipo_relacion_origen", length = 24)
    private String tipoRelacionOrigen;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_licitacion")
    private LicitacionEntity licitacion;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_proveedor", nullable = false)
    private ProveedorLicenciaEntity proveedor;
    @Column(name = "id_funcionario_ti_registro", nullable = false)
    private Integer funcionarioRegistroId;
    @Column(name = "numero_contrato", nullable = false, length = 100)
    private String numeroContrato;
    @Column(name = "nombre_contrato", nullable = false, length = 255)
    private String nombreContrato;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_tipo_contrato", nullable = false)
    private CatTipoContratoEntity tipoContrato;
    @Column(name = "monto_total", precision = 15, scale = 2)
    private BigDecimal montoTotal;
    @Column(name = "fecha_inicio", nullable = false)
    private LocalDate fechaInicio;
    @Column(name = "fecha_termino", nullable = false)
    private LocalDate fechaTermino;
    @Column(name = "permite_renovacion", nullable = false)
    private boolean permiteRenovacion;
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Enumerated(EnumType.STRING)
    @Column(name = "estado_contrato", nullable = false, columnDefinition = "contrato_estado")
    private Estado estado;
    @Column(name = "dias_alerta_contrato", nullable = false)
    private Integer diasAlerta;
    @Column(name = "fecha_registro", insertable = false, updatable = false)
    private Instant fechaRegistro;
    @Column(name = "id_expediente_origen")
    private Long expedienteOrigenId;
    @Column(name = "url_expediente_digital", length = 500)
    private String urlExpedienteDigital;
    @Column(name = "habilitada", nullable = false)
    private boolean habilitada = true;

    protected ContratoEntity() {}

    public ContratoEntity(ContratoEntity origen, String tipoRelacion, LicitacionEntity licitacion,
            ProveedorLicenciaEntity proveedor, Integer funcionarioRegistroId, String numeroContrato,
            String nombreContrato, CatTipoContratoEntity tipoContrato, BigDecimal montoTotal,
            LocalDate fechaInicio, LocalDate fechaTermino, boolean permiteRenovacion, String estado, Integer diasAlerta) {
        this.contratoOrigen = origen;
        this.tipoRelacionOrigen = tipoRelacion;
        this.licitacion = licitacion;
        this.proveedor = proveedor;
        this.funcionarioRegistroId = funcionarioRegistroId;
        this.numeroContrato = numeroContrato;
        this.nombreContrato = nombreContrato;
        this.tipoContrato = tipoContrato;
        this.montoTotal = montoTotal;
        this.fechaInicio = fechaInicio;
        this.fechaTermino = fechaTermino;
        this.permiteRenovacion = permiteRenovacion;
        this.estado = Estado.from(estado);
        this.diasAlerta = diasAlerta;
    }

    public void actualizar(ContratoEntity origen, String tipoRelacion, LicitacionEntity licitacion,
            ProveedorLicenciaEntity proveedor, String numero, String nombre, CatTipoContratoEntity tipo,
            BigDecimal monto, LocalDate inicio, LocalDate termino, boolean renovacion, String estado, Integer dias) {
        this.contratoOrigen = origen;
        this.tipoRelacionOrigen = tipoRelacion;
        this.licitacion = licitacion;
        this.proveedor = proveedor;
        this.numeroContrato = numero;
        this.nombreContrato = nombre;
        this.tipoContrato = tipo;
        this.montoTotal = monto;
        this.fechaInicio = inicio;
        this.fechaTermino = termino;
        this.permiteRenovacion = renovacion;
        this.estado = Estado.from(estado);
        this.diasAlerta = dias;
    }
    public void asociarExpediente(Long expedienteId, String url) { this.expedienteOrigenId = expedienteId; this.urlExpedienteDigital = url; }
    public void setHabilitada(boolean habilitada) { this.habilitada = habilitada; }
    public Integer getId() { return id; }
    public ContratoEntity getContratoOrigen() { return contratoOrigen; }
    public String getTipoRelacionOrigen() { return tipoRelacionOrigen; }
    public LicitacionEntity getLicitacion() { return licitacion; }
    public ProveedorLicenciaEntity getProveedor() { return proveedor; }
    public Integer getFuncionarioRegistroId() { return funcionarioRegistroId; }
    public String getNumeroContrato() { return numeroContrato; }
    public String getNombreContrato() { return nombreContrato; }
    public CatTipoContratoEntity getTipoContrato() { return tipoContrato; }
    public BigDecimal getMontoTotal() { return montoTotal; }
    public LocalDate getFechaInicio() { return fechaInicio; }
    public LocalDate getFechaTermino() { return fechaTermino; }
    public boolean isPermiteRenovacion() { return permiteRenovacion; }
    public Estado getEstado() { return estado; }
    public Integer getDiasAlerta() { return diasAlerta; }
    public Instant getFechaRegistro() { return fechaRegistro; }
    public Long getExpedienteOrigenId() { return expedienteOrigenId; }
    public String getUrlExpedienteDigital() { return urlExpedienteDigital; }
    public boolean isHabilitada() { return habilitada; }
}
