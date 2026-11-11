package cl.gorearaucania.dti.modules.funcionario.dto;

public record FuncionarioResumenDto(
        Integer id,
        String rut,
        String nombreCompleto,
        String cargo,
        String correoInstitucional,
        UnidadOrganizacionalDto unidad,
        String estadoOperativo) {}
