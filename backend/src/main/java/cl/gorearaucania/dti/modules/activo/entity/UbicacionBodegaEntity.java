package cl.gorearaucania.dti.modules.activo.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "ubicacion_bodega", schema = "public")
public class UbicacionBodegaEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_bodega") private Integer id;
    @Column(name = "nombre_bodega", nullable = false, length = 100) private String nombre;
    @Column(name = "descripcion_ubicacion", length = 255) private String descripcion;
    protected UbicacionBodegaEntity() {}
    public Integer getId() { return id; }
    public String getNombre() { return nombre; }
    public String getDescripcion() { return descripcion; }
}
