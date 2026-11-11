package cl.gorearaucania.dti.modules.funcionario.dto;

public record ValidacionIdentificadoresFuncionarioDto(String rutNormalizado, boolean rutValido,
        boolean rutExistente, boolean correoInstitucionalExistente) {}
