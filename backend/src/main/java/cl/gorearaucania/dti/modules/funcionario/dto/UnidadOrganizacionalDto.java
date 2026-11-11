package cl.gorearaucania.dti.modules.funcionario.dto;

public record UnidadOrganizacionalDto(
        Integer idUnidad,
        String nombre,
        String tipoNivel,
        String sigla,
        Integer idUnidadPadre) {}
