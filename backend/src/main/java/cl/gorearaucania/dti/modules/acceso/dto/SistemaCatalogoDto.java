package cl.gorearaucania.dti.modules.acceso.dto;

public record SistemaCatalogoDto(
        Integer idSistema,
        String codigoCatalogo,
        String grupo,
        String subgrupo,
        String nombre,
        String descripcion,
        String estadoSistema) {}
