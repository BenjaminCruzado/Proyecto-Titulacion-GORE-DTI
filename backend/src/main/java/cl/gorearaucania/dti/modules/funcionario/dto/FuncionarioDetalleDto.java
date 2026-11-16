package cl.gorearaucania.dti.modules.funcionario.dto;

import java.time.LocalDate;

public record FuncionarioDetalleDto(
        Integer id,
        String rut,
        String primerNombre,
        String segundoNombre,
        String primerApellido,
        String segundoApellido,
        Integer codigoMethasys,
        String telefonoPersonal,
        String correoPersonal,
        String correoInstitucional,
        String cargo,
        String rolSistema,
        String vinculoInstitucional,
        String estadoOperativo,
        String pisoUbicacion,
        LocalDate fechaIngreso,
        UnidadOrganizacionalDto unidad,
        String dependenciaJerarquica,
        String siglaDependenciaJerarquica,
        FuncionarioJefaturaDto jefeDirecto) {
    public record FuncionarioJefaturaDto(Integer id, String nombreCompleto) {}
}
