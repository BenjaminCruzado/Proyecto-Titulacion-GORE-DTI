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
import cl.gorearaucania.dti.modules.activo.entity.ActivoEnums.TipoInterfaz;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "interfaz_red", schema = "public")
public class InterfazRedEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_interfaz") private Integer id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_activo", nullable = false) private ActivoInventarioEntity activo;
    @Enumerated(EnumType.STRING) @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "tipo_interfaz", nullable = false, columnDefinition = "interfaz_tipo") private TipoInterfaz tipo;
    @Column(name = "direccion_mac", nullable = false, columnDefinition = "macaddr") private String direccionMac;
    @Column(name = "direccion_ip", columnDefinition = "inet") private String direccionIp;
    protected InterfazRedEntity() {}
    public Integer getId() { return id; }
    public ActivoInventarioEntity getActivo() { return activo; }
}
