package cl.gorearaucania.dti.modules.contrato.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "cat_estado_licitacion", schema = "public")
public class CatEstadoLicitacionEntity {
    @Id
    @Column(name = "id_estado_licitacion")
    private Integer id;

    @Column(name = "nombre_estado", nullable = false, length = 50)
    private String nombre;

    @Column(name = "orden_flujo", nullable = false)
    private Integer orden;

    protected CatEstadoLicitacionEntity() {}
    public Integer getId() { return id; }
    public String getNombre() { return nombre; }
    public Integer getOrden() { return orden; }
}
