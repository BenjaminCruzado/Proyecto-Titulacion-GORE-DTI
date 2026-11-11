package cl.gorearaucania.dti.modules.funcionario.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "unidad_organizacional")
public class UnidadOrganizacionalEntity {
    @Id
    @Column(name = "id_unidad_org")
    private Integer idUnidadOrg;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_unidad_org_padre")
    private UnidadOrganizacionalEntity unidadPadre;

    @Column(name = "nombre_unidad_org", nullable = false)
    private String nombreUnidadOrg;

    @Column(name = "tipo_nivel", nullable = false, columnDefinition = "unidad_tipo_nivel")
    private String tipoNivel;

    @Column(name = "sigla")
    private String sigla;

    protected UnidadOrganizacionalEntity() {}

    public Integer getIdUnidadOrg() { return idUnidadOrg; }
    public UnidadOrganizacionalEntity getUnidadPadre() { return unidadPadre; }
    public String getNombreUnidadOrg() { return nombreUnidadOrg; }
    public String getTipoNivel() { return tipoNivel; }
    public String getSigla() { return sigla; }
}
