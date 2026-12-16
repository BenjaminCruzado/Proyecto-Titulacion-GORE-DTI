package cl.gorearaucania.dti.modules.contrato.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "cat_tipo_contrato", schema = "public")
public class CatTipoContratoEntity {
    @Id
    @Column(name = "id_tipo_contrato")
    private Integer id;

    @Column(name = "nombre_tipo", nullable = false, length = 100)
    private String nombre;

    @Column(name = "descripcion_normativa", length = 225)
    private String descripcion;

    @Column(name = "activo", nullable = false)
    private boolean activo;

    protected CatTipoContratoEntity() {}
    public Integer getId() { return id; }
    public String getNombre() { return nombre; }
    public String getDescripcion() { return descripcion; }
    public boolean isActivo() { return activo; }
}
