package cl.gorearaucania.dti.modules.contrato.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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

@Entity
@Table(name = "licitacion", schema = "public")
public class LicitacionEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_licitacion")
    private Integer id;

    @Column(name = "id_funcionario_ti_registro", nullable = false)
    private Integer funcionarioRegistroId;

    @Column(name = "numero_licitacion_id", nullable = false, length = 100)
    private String numeroLicitacionId;

    @Column(name = "nombre_licitacion", nullable = false, length = 255)
    private String nombre;

    @Column(name = "url_expediente_digital", nullable = false, length = 500)
    private String urlExpedienteDigital;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_estado_licitacion", nullable = false)
    private CatEstadoLicitacionEntity estado;

    @Column(name = "fecha_publicacion")
    private LocalDate fechaPublicacion;
    @Column(name = "fecha_cierre")
    private LocalDate fechaCierre;
    @Column(name = "fecha_adjudicacion")
    private LocalDate fechaAdjudicacion;
    @Column(name = "fecha_resolucion_adjudicacion")
    private LocalDate fechaResolucionAdjudicacion;
    @Column(name = "numero_resolucion_adjudicacion", length = 100)
    private String numeroResolucionAdjudicacion;
    @Column(name = "presupuesto_estimado", precision = 15, scale = 2)
    private BigDecimal presupuestoEstimado;
    @Column(name = "monto_adjudicado", precision = 15, scale = 2)
    private BigDecimal montoAdjudicado;
    @Column(name = "fecha_registro", nullable = false, insertable = false, updatable = false)
    private Instant fechaRegistro;
    @Column(name = "id_expediente_origen")
    private Long expedienteOrigenId;
    @Column(name = "habilitada", nullable = false)
    private boolean habilitada = true;

    protected LicitacionEntity() {}

    public LicitacionEntity(Integer funcionarioRegistroId, String numeroLicitacionId, String nombre,
            String urlExpedienteDigital, CatEstadoLicitacionEntity estado, LocalDate fechaPublicacion,
            LocalDate fechaCierre, LocalDate fechaAdjudicacion, LocalDate fechaResolucionAdjudicacion,
            String numeroResolucionAdjudicacion, BigDecimal presupuestoEstimado, BigDecimal montoAdjudicado) {
        this.funcionarioRegistroId = funcionarioRegistroId;
        this.numeroLicitacionId = numeroLicitacionId;
        this.nombre = nombre;
        this.urlExpedienteDigital = urlExpedienteDigital;
        this.estado = estado;
        actualizar(fechaPublicacion, fechaCierre, fechaAdjudicacion, fechaResolucionAdjudicacion,
                numeroResolucionAdjudicacion, presupuestoEstimado, montoAdjudicado);
    }

    public void actualizar(String numero, String nombre, String url, CatEstadoLicitacionEntity estado,
            LocalDate publicacion, LocalDate cierre, LocalDate adjudicacion, LocalDate resolucion,
            String numeroResolucion, BigDecimal presupuesto, BigDecimal monto) {
        this.numeroLicitacionId = numero;
        this.nombre = nombre;
        this.urlExpedienteDigital = url;
        this.estado = estado;
        actualizar(publicacion, cierre, adjudicacion, resolucion, numeroResolucion, presupuesto, monto);
    }

    private void actualizar(LocalDate publicacion, LocalDate cierre, LocalDate adjudicacion, LocalDate resolucion,
            String numeroResolucion, BigDecimal presupuesto, BigDecimal monto) {
        this.fechaPublicacion = publicacion;
        this.fechaCierre = cierre;
        this.fechaAdjudicacion = adjudicacion;
        this.fechaResolucionAdjudicacion = resolucion;
        this.numeroResolucionAdjudicacion = numeroResolucion;
        this.presupuestoEstimado = presupuesto;
        this.montoAdjudicado = monto;
    }

    public void asociarExpediente(Long expedienteId) { this.expedienteOrigenId = expedienteId; }
    public void setHabilitada(boolean habilitada) { this.habilitada = habilitada; }
    public Integer getId() { return id; }
    public Integer getFuncionarioRegistroId() { return funcionarioRegistroId; }
    public String getNumeroLicitacionId() { return numeroLicitacionId; }
    public String getNombre() { return nombre; }
    public String getUrlExpedienteDigital() { return urlExpedienteDigital; }
    public CatEstadoLicitacionEntity getEstado() { return estado; }
    public LocalDate getFechaPublicacion() { return fechaPublicacion; }
    public LocalDate getFechaCierre() { return fechaCierre; }
    public LocalDate getFechaAdjudicacion() { return fechaAdjudicacion; }
    public LocalDate getFechaResolucionAdjudicacion() { return fechaResolucionAdjudicacion; }
    public String getNumeroResolucionAdjudicacion() { return numeroResolucionAdjudicacion; }
    public BigDecimal getPresupuestoEstimado() { return presupuestoEstimado; }
    public BigDecimal getMontoAdjudicado() { return montoAdjudicado; }
    public Instant getFechaRegistro() { return fechaRegistro; }
    public Long getExpedienteOrigenId() { return expedienteOrigenId; }
    public boolean isHabilitada() { return habilitada; }
}
