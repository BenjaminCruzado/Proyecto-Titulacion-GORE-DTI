package cl.gorearaucania.dti.modules.induccion.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;

@Embeddable
public class FichaInduccionCategoriaId implements Serializable {
    @Column(name = "id_ficha")
    private Integer idFicha;

    @Column(name = "id_categoria_induccion")
    private Integer idCategoriaInduccion;

    protected FichaInduccionCategoriaId() {}

    public FichaInduccionCategoriaId(Integer idFicha, Integer idCategoriaInduccion) {
        this.idFicha = idFicha;
        this.idCategoriaInduccion = idCategoriaInduccion;
    }

    public Integer getIdFicha() { return idFicha; }
    public Integer getIdCategoriaInduccion() { return idCategoriaInduccion; }

    @Override public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof FichaInduccionCategoriaId that)) return false;
        return Objects.equals(idFicha, that.idFicha)
                && Objects.equals(idCategoriaInduccion, that.idCategoriaInduccion);
    }

    @Override public int hashCode() { return Objects.hash(idFicha, idCategoriaInduccion); }
}
