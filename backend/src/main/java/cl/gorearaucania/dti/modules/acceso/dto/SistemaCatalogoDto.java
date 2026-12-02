package cl.gorearaucania.dti.modules.acceso.dto;

public record SistemaCatalogoDto(
        Integer idSistema,
        String codigoCatalogo,
        String grupo,
        String subgrupo,
        String nombre,
        String descripcion,
        String estadoSistema,
        boolean esCarpetaCompartida) {
    public SistemaCatalogoDto(Integer idSistema, String codigoCatalogo, String grupo, String subgrupo,
            String nombre, String descripcion, String estadoSistema) {
        this(idSistema, codigoCatalogo, grupo, subgrupo, nombre, descripcion, estadoSistema,
                "Carpetas compartidas en Drive".equals(grupo));
    }
}
