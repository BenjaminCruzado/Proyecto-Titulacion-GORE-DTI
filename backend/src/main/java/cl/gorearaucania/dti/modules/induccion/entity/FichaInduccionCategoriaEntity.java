package cl.gorearaucania.dti.modules.induccion.entity;

import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;

@Entity
@Table(name = "ficha_induccion_categoria", schema = "public")
public class FichaInduccionCategoriaEntity {
    @EmbeddedId
    private FichaInduccionCategoriaId id;

    @MapsId("idFicha")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_ficha", nullable = false)
    private FichaInduccionEntity ficha;

    @MapsId("idCategoriaInduccion")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_categoria_induccion", nullable = false)
    private CategoriaInduccionEntity categoria;

    protected FichaInduccionCategoriaEntity() {}

    public FichaInduccionCategoriaEntity(FichaInduccionEntity ficha, CategoriaInduccionEntity categoria) {
        this.ficha = ficha;
        this.categoria = categoria;
        this.id = new FichaInduccionCategoriaId(ficha.getIdFicha(), categoria.getIdCategoriaInduccion());
    }

    public FichaInduccionCategoriaId getId() { return id; }
    public FichaInduccionEntity getFicha() { return ficha; }
    public CategoriaInduccionEntity getCategoria() { return categoria; }
}
