package cl.gorearaucania.dti.modules.induccion.repository;

import cl.gorearaucania.dti.modules.induccion.dto.InduccionDtos.CategoriaDto;
import cl.gorearaucania.dti.modules.induccion.dto.InduccionDtos.FichaDto;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/** Persistence contract used by the induction service. Implemented with Spring Data JPA and EntityManager. */
public interface InduccionRepository {
    List<CategoriaDto> categorias(boolean soloPublicadas);
    CategoriaDto findCategoria(int id);
    CategoriaDto findCategoriaNormalizada(String normalizada);
    CategoriaDto insertarCategoriaSiNoExiste(String nombre);
    CategoriaDto renombrarCategoria(int id, String nombre);
    CategoriaDto bloquearCategoria(int id);
    int eliminarCategoriaVacia(int id);
    List<FichaAsociadaBase> bloquearFichasAsociadas(int idCategoria);
    List<FichaAsociadaBase> fichasAsociadas(int idCategoria);
    void bloquearAsociacionesDeFichas(Collection<Integer> fichaIds);
    List<FichaDto> fichas(String q, Integer categoriaId, boolean sinCategoria, String estado, int page, int size);
    long contarFichas(String q, Integer categoriaId, boolean sinCategoria, String estado);
    FichaDto ficha(int id);
    FichaDto insertarFicha(String title, String summary, String url, String state, int creatorId);
    void insertarAsociaciones(int fichaId, Collection<Integer> categoryIds);
    List<Integer> categoriasDeFicha(int idFicha);
    void bloquearCategorias(Collection<Integer> ids);
    FichaDto bloquearFicha(int idFicha);
    void actualizarFicha(int id, String title, String summary, String url, String state);
    void reemplazarAsociaciones(int idFicha, Collection<Integer> ids);
    int borrarAsociacionesCategoria(int idCategoria);
    void marcarFichasModificadas(List<Integer> fichaIds);
    int eliminarFicha(int id);
    Map<Integer, List<CategoriaDto>> categoriasDe(Collection<Integer> fichaIds);

    record FichaAsociadaBase(int idFicha, String titulo, String bajadaResumen, String url,
                             String estado, OffsetDateTime fechaCreacion, OffsetDateTime fechaModificacion) {}

    final class MissingCategoryException extends RuntimeException {}
}
