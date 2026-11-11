package cl.gorearaucania.dti.modules.funcionario.repository;

public interface UnidadOrganizacionalProjection {
    Integer getIdUnidad();
    String getNombre();
    String getTipoNivel();
    String getSigla();
    Integer getIdUnidadPadre();
}
