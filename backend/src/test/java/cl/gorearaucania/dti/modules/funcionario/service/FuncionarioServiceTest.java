package cl.gorearaucania.dti.modules.funcionario.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import cl.gorearaucania.dti.modules.funcionario.repository.FuncionarioRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class FuncionarioServiceTest {
    @Mock private FuncionarioRepository repository;
    @InjectMocks private FuncionarioService service;

    @Test
    void buscaPaginadaNormalizaTextoYFiltraUnidadExacta() {
        when(repository.buscar(eq(true), eq("%Gonz%"), eq(12), any(Pageable.class))).thenReturn(Page.empty());

        var result = service.buscar("  Gonz  ", 12, 1, 25, "rut,desc");

        assertEquals(0, result.totalElementos());
        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(repository).buscar(eq(true), eq("%Gonz%"), eq(12), captor.capture());
        assertEquals(PageRequest.of(1, 25, org.springframework.data.domain.Sort.by("rut").descending()
                .and(org.springframework.data.domain.Sort.by("idFuncionario"))), captor.getValue());
    }

    @Test
    void directorioSinFiltrosBuscaTodoConPaginacionPorDefecto() {
        when(repository.buscar(eq(false), eq("%"), isNull(), any(Pageable.class))).thenReturn(Page.empty());

        service.buscar(null, null, 0, 20, null);

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(repository).buscar(eq(false), eq("%"), isNull(), captor.capture());
        assertEquals(20, captor.getValue().getPageSize());
        assertEquals(0, captor.getValue().getPageNumber());
        assertEquals(java.util.List.of("primerApellido", "primerNombre", "idFuncionario"),
                captor.getValue().getSort().stream().map(org.springframework.data.domain.Sort.Order::getProperty).toList());
    }

    @Test
    void busquedaVaciaSeTrataComoAusenciaDeTexto() {
        when(repository.buscar(eq(false), eq("%"), isNull(), any(Pageable.class))).thenReturn(Page.empty());

        service.buscar("   ", null, 0, 20, null);

        verify(repository).buscar(eq(false), eq("%"), isNull(), any(Pageable.class));
    }

    @Test
    void rechazaTamanoFueraDelLimite() {
        assertThrows(ResponseStatusException.class, () -> service.buscar(null, null, 0, 101, null));
    }

    @Test
    void busquedaDeJefaturaNormalizaEspaciosYDevuelvePagina() {
        when(repository.buscarCoincidenciasJefatura(eq("María González"), any(Pageable.class)))
                .thenReturn(Page.empty());

        var resultado = service.buscarCoincidenciasJefatura("  María   González  ", 0, 10);

        assertEquals(0, resultado.totalElementos());
        verify(repository).buscarCoincidenciasJefatura(eq("María González"), any(Pageable.class));
    }

    @Test
    void busquedaDeJefaturaRequiereTextoYValidaPaginacion() {
        assertThrows(ResponseStatusException.class, () -> service.buscarCoincidenciasJefatura(" ", 0, 10));
        assertThrows(ResponseStatusException.class, () -> service.buscarCoincidenciasJefatura("nombre", 0, 101));
    }
}
