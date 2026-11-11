package cl.gorearaucania.dti.modules.funcionario.service;

import cl.gorearaucania.dti.modules.funcionario.dto.FuncionarioDetalleDto;
import cl.gorearaucania.dti.modules.funcionario.dto.FuncionarioResumenDto;
import cl.gorearaucania.dti.modules.funcionario.dto.PaginaDto;
import cl.gorearaucania.dti.modules.funcionario.dto.UnidadOrganizacionalDto;
import cl.gorearaucania.dti.modules.funcionario.dto.ValidacionIdentificadoresFuncionarioDto;
import cl.gorearaucania.dti.modules.funcionario.entity.FuncionarioEntity;
import cl.gorearaucania.dti.modules.funcionario.entity.UnidadOrganizacionalEntity;
import cl.gorearaucania.dti.modules.funcionario.repository.FuncionarioRepository;
import java.util.List;
import java.util.Locale;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
public class FuncionarioService {
    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_QUERY_LENGTH = 100;
    private static final List<String> DEFAULT_SORT = List.of("primerApellido,asc", "primerNombre,asc", "idFuncionario,asc");

    private final FuncionarioRepository repository;

    public FuncionarioService(FuncionarioRepository repository) {
        this.repository = repository;
    }

    public PaginaDto<FuncionarioResumenDto> buscar(String q, Integer unidadId, int page, int size, String sort) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Paginación inválida");
        }
        if (unidadId != null && unidadId < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "unidadId debe ser positivo");
        }
        String texto = q == null ? null : q.trim();
        if (texto != null && texto.isEmpty()) texto = null;
        if (texto != null && texto.length() > MAX_QUERY_LENGTH) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "q no puede superar 100 caracteres");
        }
        boolean buscarTexto = texto != null;
        String patron = buscarTexto ? "%" + texto + "%" : "%";

        Pageable pageable = PageRequest.of(page, size, sort(sort));
        Page<FuncionarioResumenDto> resultados = repository.buscar(buscarTexto, patron, unidadId, pageable)
                .map(FuncionarioService::aResumen);
        return PaginaDto.desde(resultados);
    }

    public PaginaDto<FuncionarioResumenDto> buscarCoincidenciasJefatura(String q, int page, int size) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Paginación inválida");
        }
        String texto = q == null ? "" : q.trim().replaceAll("\\s+", " ");
        if (texto.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "q es obligatorio");
        }
        if (texto.length() > MAX_QUERY_LENGTH) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "q no puede superar 100 caracteres");
        }
        Pageable pageable = PageRequest.of(page, size);
        Page<FuncionarioResumenDto> resultados = repository.buscarCoincidenciasJefatura(texto, pageable)
                .map(FuncionarioService::aResumen);
        return PaginaDto.desde(resultados);
    }

    public FuncionarioDetalleDto obtener(Integer id) {
        if (id == null || id < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "id debe ser positivo");
        }
        FuncionarioEntity funcionario = repository.findWithUnidadAndJefeDirectoByIdFuncionario(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Funcionario no encontrado"));
        FuncionarioDetalleDto.FuncionarioJefaturaDto jefe = funcionario.getJefeDirecto() == null ? null
                : new FuncionarioDetalleDto.FuncionarioJefaturaDto(
                        funcionario.getJefeDirecto().getIdFuncionario(), nombreCompleto(funcionario.getJefeDirecto()));
        return new FuncionarioDetalleDto(funcionario.getIdFuncionario(), funcionario.getRut(),
                funcionario.getPrimerNombre(), funcionario.getSegundoNombre(), funcionario.getPrimerApellido(),
                funcionario.getSegundoApellido(), funcionario.getCodigoMethasys(), funcionario.getCorreoInstitucional(),
                funcionario.getCargo(), funcionario.getRolSistema(), funcionario.getVinculoInstitucional(),
                funcionario.getEstadoOperativo(), funcionario.getPisoUbicacion(), funcionario.getFechaIngreso(),
                unidadDto(funcionario.getUnidadOrganizacional()), jefe);
    }

    public ValidacionIdentificadoresFuncionarioDto validarIdentificadores(String rut, String correoInstitucional) {
        String normalizado = normalizarRut(rut);
        boolean valido = rutValido(normalizado);
        boolean existeRut = valido && repository.existeRutExacto(normalizado);
        boolean existeCorreo = correoInstitucional != null && !correoInstitucional.isBlank()
                && repository.existeCorreoInstitucional(correoInstitucional.trim());
        return new ValidacionIdentificadoresFuncionarioDto(normalizado, valido, existeRut, existeCorreo);
    }

    private static String normalizarRut(String valor) {
        if (valor == null) return "";
        String rut = valor.replace(".", "").replaceAll("\\s", "").replace("-", "").toUpperCase(Locale.ROOT);
        if (!rut.matches("[0-9]{7,8}[0-9K]")) return "";
        return rut.substring(0, rut.length() - 1) + "-" + rut.charAt(rut.length() - 1);
    }

    private static boolean rutValido(String rut) {
        if (rut == null || !rut.matches("[0-9]{7,8}-[0-9K]")) return false;
        String[] partes = rut.split("-");
        int suma = 0, factor = 2;
        for (int i = partes[0].length() - 1; i >= 0; i--) {
            suma += Character.digit(partes[0].charAt(i), 10) * factor;
            factor = factor == 7 ? 2 : factor + 1;
        }
        int dv = 11 - suma % 11;
        String esperado = dv == 11 ? "0" : dv == 10 ? "K" : Integer.toString(dv);
        return esperado.equals(partes[1]);
    }

    private static Sort sort(String requested) {
        List<String> sortOptions = requested == null || requested.isBlank() ? DEFAULT_SORT : List.of(requested);
        Sort result = Sort.unsorted();
        for (String option : sortOptions) {
            String[] pieces = option.split(",", -1);
            if (pieces.length > 2 || pieces[0].isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "sort inválido");
            }
            String property = switch (pieces[0]) {
                case "rut" -> "rut";
                case "primerNombre" -> "primerNombre";
                case "primerApellido" -> "primerApellido";
                case "cargo" -> "cargo";
                case "idFuncionario" -> "idFuncionario";
                case "unidad" -> "unidadOrganizacional.nombreUnidadOrg";
                default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Campo sort no permitido");
            };
            Sort.Direction direction = pieces.length == 1 ? Sort.Direction.ASC : parseDirection(pieces[1]);
            result = result.and(Sort.by(direction, property));
        }
        if (result.getOrderFor("idFuncionario") == null) {
            result = result.and(Sort.by(Sort.Direction.ASC, "idFuncionario"));
        }
        return result;
    }

    private static Sort.Direction parseDirection(String value) {
        try {
            return Sort.Direction.fromString(value.toLowerCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Dirección sort debe ser asc o desc");
        }
    }

    private static FuncionarioResumenDto aResumen(FuncionarioEntity funcionario) {
        return new FuncionarioResumenDto(funcionario.getIdFuncionario(), funcionario.getRut(),
                nombreCompleto(funcionario), funcionario.getCargo(), funcionario.getCorreoInstitucional(),
                unidadDto(funcionario.getUnidadOrganizacional()), funcionario.getEstadoOperativo());
    }

    private static UnidadOrganizacionalDto unidadDto(UnidadOrganizacionalEntity unidad) {
        return new UnidadOrganizacionalDto(unidad.getIdUnidadOrg(), unidad.getNombreUnidadOrg(), unidad.getTipoNivel(),
                unidad.getSigla(), unidad.getUnidadPadre() == null ? null : unidad.getUnidadPadre().getIdUnidadOrg());
    }

    private static String nombreCompleto(FuncionarioEntity funcionario) {
        return java.util.stream.Stream.of(funcionario.getPrimerNombre(), funcionario.getSegundoNombre(), funcionario.getPrimerApellido(),
                        funcionario.getSegundoApellido())
                .filter(value -> value != null && !value.isBlank())
                .collect(java.util.stream.Collectors.joining(" "));
    }
}
