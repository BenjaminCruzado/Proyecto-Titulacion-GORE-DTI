package cl.gorearaucania.dti.modules.activo.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import cl.gorearaucania.dti.modules.activo.entity.ActivoEnums.Categoria;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "tipo_equipo", schema = "public")
public class TipoEquipoEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_tipo_equipo") private Integer id;
    @Column(name = "nombre_tipo", nullable = false, length = 50) private String nombre;
    @Column(name = "requiere_detalle_pc", nullable = false) private boolean requiereDetallePc;
    @Enumerated(EnumType.STRING) @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "categoria_predeterminada", columnDefinition = "activo_categoria_equipo") private Categoria categoriaPredeterminada;
    protected TipoEquipoEntity() {}
    public Integer getId() { return id; }
    public String getNombre() { return nombre; }
    public boolean isRequiereDetallePc() { return requiereDetallePc; }
    public Categoria getCategoriaPredeterminada() { return categoriaPredeterminada; }
}
