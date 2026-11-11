package cl.gorearaucania.dti.modules.funcionario.dto;

import java.util.List;
import org.springframework.data.domain.Page;

public record PaginaDto<T>(
        List<T> contenido,
        int pagina,
        int tamano,
        long totalElementos,
        int totalPaginas) {
    public static <T> PaginaDto<T> desde(Page<T> page) {
        return new PaginaDto<>(page.getContent(), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages());
    }
}
