package cl.gorearaucania.dti.modules.contrato.entity;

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
import java.time.LocalDate;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "boleta_garantia", schema = "public")
public class GarantiaEntity {
    public enum Tipo {
        SERIEDAD_OFERTA("Seriedad_Oferta"), FIEL_CUMPLIMIENTO("Fiel_Cumplimiento"),
        CORRECTA_EJECUCION("Correcta_Ejecucion"), ANTICIPO("Anticipo"),
        BOLETA_BANCARIA("Boleta_Bancaria"), POLIZA_SEGURO("Poliza_Seguro"), OTROS("Otros");
        @EnumeratedValue private final String value;
        Tipo(String value) { this.value = value; }
        public String value() { return value; }
        public static Tipo from(String value) {
            for (Tipo item : values()) if (item.value.equals(value)) return item;
            throw new IllegalArgumentException("Tipo de garantía desconocido: " + value);
        }
    }
    public enum Estado {
        VIGENTE("Vigente"), POR_VENCER("Por Vencer"), VENCIDA("Vencida"),
        COBRADA("Cobrada"), DEVUELTA("Devuelta"), LIBERADA("Liberada");
        @EnumeratedValue private final String value;
        Estado(String value) { this.value = value; }
        public String value() { return value; }
        public static Estado from(String value) {
            for (Estado item : values()) if (item.value.equals(value)) return item;
            throw new IllegalArgumentException("Estado de garantía desconocido: " + value);
        }
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_garantia")
    private Integer id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_contrato", nullable = false)
    private ContratoEntity contrato;
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_garantia", nullable = false, columnDefinition = "garantia_tipo")
    private Tipo tipo;
    @Column(name = "otro_instrumento", length = 100)
    private String otroInstrumento;
    @Column(name = "codigo_documento", nullable = false, length = 100)
    private String codigoDocumento;
    @Column(name = "banco_emisor", nullable = false, length = 100)
    private String bancoEmisor;
    @Column(name = "monto_garantizado", nullable = false, precision = 15, scale = 2)
    private BigDecimal montoGarantizado;
    @Column(name = "fecha_vencimiento", nullable = false)
    private LocalDate fechaVencimiento;
    @Column(name = "dias_alerta_garantia", nullable = false)
    private Integer diasAlerta;
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Enumerated(EnumType.STRING)
    @Column(name = "estado_garantia", nullable = false, columnDefinition = "garantia_estado")
    private Estado estado;
    @Column(name = "habilitada", nullable = false)
    private boolean habilitada = true;

    protected GarantiaEntity() {}
    public GarantiaEntity(ContratoEntity contrato, String tipo, String otroInstrumento, String codigo,
            String emisor, BigDecimal monto, LocalDate vencimiento, Integer diasAlerta, String estado) {
        this.contrato = contrato;
        actualizar(tipo, otroInstrumento, codigo, emisor, monto, vencimiento, diasAlerta, estado);
    }
    public void actualizar(String tipo, String otroInstrumento, String codigo, String emisor,
            BigDecimal monto, LocalDate vencimiento, Integer diasAlerta, String estado) {
        this.tipo = Tipo.from(tipo);
        this.otroInstrumento = otroInstrumento;
        this.codigoDocumento = codigo;
        this.bancoEmisor = emisor;
        this.montoGarantizado = monto;
        this.fechaVencimiento = vencimiento;
        this.diasAlerta = diasAlerta;
        this.estado = Estado.from(estado);
    }
    public Integer getId() { return id; }
    public ContratoEntity getContrato() { return contrato; }
    public Tipo getTipo() { return tipo; }
    public String getOtroInstrumento() { return otroInstrumento; }
    public String getCodigoDocumento() { return codigoDocumento; }
    public String getBancoEmisor() { return bancoEmisor; }
    public BigDecimal getMontoGarantizado() { return montoGarantizado; }
    public LocalDate getFechaVencimiento() { return fechaVencimiento; }
    public Integer getDiasAlerta() { return diasAlerta; }
    public Estado getEstado() { return estado; }
    public void setHabilitada(boolean habilitada) { this.habilitada = habilitada; }
    public boolean isHabilitada() { return habilitada; }
}
