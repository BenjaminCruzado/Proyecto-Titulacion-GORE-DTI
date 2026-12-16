package cl.gorearaucania.dti.modules.activo.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;

@Entity
@Table(name = "cat_procesador", schema = "public")
public class CatProcesadorEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_procesador") private Integer id;
    @Column(name = "marca", nullable = false, length = 20) private String marca;
    @Column(name = "modelo_familia", nullable = false, length = 100) private String modeloFamilia;
    @Column(name = "modelo_especifico", length = 100) private String modeloEspecifico;
    @Column(name = "fecha_creacion", insertable = false, updatable = false) private OffsetDateTime fechaCreacion;
    protected CatProcesadorEntity() {}
    public Integer getId() { return id; }
    public String getMarca() { return marca; }
    public String getModeloFamilia() { return modeloFamilia; }
    public String getModeloEspecifico() { return modeloEspecifico; }
}
