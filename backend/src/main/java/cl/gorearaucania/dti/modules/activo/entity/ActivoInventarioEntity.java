package cl.gorearaucania.dti.modules.activo.entity;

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
import java.time.LocalDate;
import cl.gorearaucania.dti.modules.activo.entity.ActivoEnums.Categoria;
import cl.gorearaucania.dti.modules.activo.entity.ActivoEnums.EstadoOperativo;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "activo_inventario", schema = "public")
public class ActivoInventarioEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_activo") private Integer id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_tipo_equipo", nullable = false) private TipoEquipoEntity tipoEquipo;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_bodega") private UbicacionBodegaEntity bodega;
    @Column(name = "numero_serie", length = 100) private String numeroSerie;
    @Enumerated(EnumType.STRING) @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "categoria_equipo", nullable = false, columnDefinition = "activo_categoria_equipo") private Categoria categoria;
    @Column(name = "marca", nullable = false, length = 50) private String marca;
    @Column(name = "modelo", nullable = false, length = 100) private String modelo;
    @Enumerated(EnumType.STRING) @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "estado_operativo", nullable = false, columnDefinition = "activo_estado_operativo") private EstadoOperativo estado;
    @Column(name = "fecha_ingreso", nullable = false) private LocalDate fechaIngreso;
    @Column(name = "numero_resolucion_baja", length = 100) private String numeroResolucionBaja;
    @Column(name = "fecha_resolucion_baja") private LocalDate fechaResolucionBaja;
    @Column(name = "identificador_visual", length = 100) private String identificadorVisual;
    protected ActivoInventarioEntity() {}
    public Integer getId() { return id; }
    public TipoEquipoEntity getTipoEquipo() { return tipoEquipo; }
    public UbicacionBodegaEntity getBodega() { return bodega; }
    public String getNumeroSerie() { return numeroSerie; }
    public Categoria getCategoria() { return categoria; }
    public String getMarca() { return marca; }
    public String getModelo() { return modelo; }
    public EstadoOperativo getEstado() { return estado; }
    public LocalDate getFechaIngreso() { return fechaIngreso; }
    public String getIdentificadorVisual() { return identificadorVisual; }
}
