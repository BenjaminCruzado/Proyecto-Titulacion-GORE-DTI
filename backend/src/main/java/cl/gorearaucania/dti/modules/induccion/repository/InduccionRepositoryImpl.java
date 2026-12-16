package cl.gorearaucania.dti.modules.induccion.repository;

import cl.gorearaucania.dti.modules.induccion.dto.InduccionDtos.CategoriaDto;
import cl.gorearaucania.dti.modules.induccion.dto.InduccionDtos.FichaDto;
import cl.gorearaucania.dti.modules.induccion.entity.CategoriaInduccionEntity;
import cl.gorearaucania.dti.modules.induccion.entity.FichaInduccionCategoriaEntity;
import cl.gorearaucania.dti.modules.induccion.entity.FichaInduccionEntity;
import cl.gorearaucania.dti.modules.induccion.entity.FichaInduccionEntity.Estado;
import jakarta.persistence.EntityManager;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class InduccionRepositoryImpl implements InduccionRepository {
    private final CategoriaInduccionJpaRepository categorias;
    private final FichaInduccionJpaRepository fichas;
    private final FichaInduccionCategoriaJpaRepository asociaciones;
    private final EntityManager entityManager;

    InduccionRepositoryImpl(CategoriaInduccionJpaRepository categorias,
                            FichaInduccionJpaRepository fichas,
                            FichaInduccionCategoriaJpaRepository asociaciones,
                            EntityManager entityManager) {
        this.categorias = categorias;
        this.fichas = fichas;
        this.asociaciones = asociaciones;
        this.entityManager = entityManager;
    }

    @Override
    @Transactional(readOnly = true)
    public List<CategoriaDto> categorias(boolean soloPublicadas) {
        return categorias.listar(soloPublicadas, Estado.Publicado).stream().map(this::dto).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public CategoriaDto findCategoria(int id) {
        return categorias.findById(id).map(this::dto).orElse(null);
    }

    @Override
    @Transactional(readOnly = true)
    public CategoriaDto findCategoriaNormalizada(String normalizada) {
        @SuppressWarnings("unchecked")
        List<CategoriaInduccionEntity> result = entityManager.createNativeQuery("""
                SELECT c.* FROM public.categoria_induccion c
                WHERE lower(normalize(regexp_replace(btrim(c.nombre_categoria), '[[:space:]]+', ' ', 'g'), NFC))
                    = lower(normalize(:nombre, NFC))
                ORDER BY c.id_categoria_induccion
                LIMIT 1
                """, CategoriaInduccionEntity.class)
                .setParameter("nombre", normalizada).getResultList();
        return result.stream().findFirst().map(this::dto).orElse(null);
    }

    @Override
    @Transactional
    public CategoriaDto insertarCategoriaSiNoExiste(String nombre) {
        // The unique index normalizes whitespace and Unicode NFC. Let PostgreSQL resolve
        // concurrent attempts atomically; this native statement still runs through JPA.
        int inserted = entityManager.createNativeQuery("""
                INSERT INTO public.categoria_induccion(nombre_categoria) VALUES (:nombre)
                ON CONFLICT DO NOTHING
                """).setParameter("nombre", nombre).executeUpdate();
        return inserted == 1 ? findCategoriaNormalizada(nombre) : null;
    }

    @Override
    @Transactional
    public CategoriaDto renombrarCategoria(int id, String nombre) {
        CategoriaInduccionEntity entity = categorias.findById(id).orElse(null);
        if (entity == null) return null;
        entity.setNombreCategoria(nombre);
        return dto(categorias.saveAndFlush(entity));
    }

    @Override
    @Transactional
    public CategoriaDto bloquearCategoria(int id) {
        return categorias.findForUpdate(id).map(this::dto).orElse(null);
    }

    @Override
    @Transactional
    public int eliminarCategoriaVacia(int id) {
        CategoriaInduccionEntity entity = categorias.findById(id).orElse(null);
        if (entity == null) return 0;
        categorias.delete(entity);
        categorias.flush();
        return 1;
    }

    @Override
    @Transactional(readOnly = true)
    public List<FichaAsociadaBase> fichasAsociadas(int idCategoria) {
        return bases(fichas.findByCategoria(idCategoria));
    }

    @Override
    @Transactional
    public List<FichaAsociadaBase> bloquearFichasAsociadas(int idCategoria) {
        return bases(fichas.findByCategoriaForUpdate(idCategoria));
    }

    private List<FichaAsociadaBase> bases(List<FichaInduccionEntity> entities) {
        return entities.stream().map(f -> new FichaAsociadaBase(f.getIdFicha(), f.getTitulo(),
                f.getBajadaResumen(), f.getUrlManualExterno(), f.getEstadoFicha().name(),
                f.getFechaCreacion(), f.getFechaUltimaModificacion())).toList();
    }

    @Override
    @Transactional
    public void bloquearAsociacionesDeFichas(Collection<Integer> fichaIds) {
        if (fichaIds.isEmpty()) return;
        asociaciones.bloquearAsociaciones(fichaIds);
    }

    @Override
    @Transactional(readOnly = true)
    public List<FichaDto> fichas(String q, Integer categoriaId, boolean sinCategoria,
                                String estado, int page, int size) {
        String texto = q == null || q.isBlank() ? "" : q.strip();
        List<Integer> ids = fichas.buscarIds(texto, categoriaId != null, categoriaId == null ? 0 : categoriaId,
                sinCategoria, estado != null, estado(estado) == null ? Estado.Borrador : estado(estado), PageRequest.of(page, size));
        if (ids.isEmpty()) return List.of();
        Map<Integer, FichaInduccionEntity> found = fichaPorId(fichas.findAllById(ids));
        Map<Integer, List<CategoriaDto>> categoryMap = categoriasDe(ids);
        return ids.stream().map(found::get).filter(Objects::nonNull)
                .map(f -> dto(f, categoryMap.getOrDefault(f.getIdFicha(), List.of()))).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public long contarFichas(String q, Integer categoriaId, boolean sinCategoria, String estado) {
        String texto = q == null || q.isBlank() ? "" : q.strip();
        return fichas.contar(texto, categoriaId != null, categoriaId == null ? 0 : categoriaId,
                sinCategoria, estado != null, estado(estado) == null ? Estado.Borrador : estado(estado));
    }

    @Override
    @Transactional(readOnly = true)
    public FichaDto ficha(int id) {
        FichaInduccionEntity ficha = fichas.findById(id).orElse(null);
        if (ficha == null) return null;
        return dto(ficha, categoriasDe(List.of(id)).getOrDefault(id, List.of()));
    }

    @Override
    @Transactional
    public FichaDto insertarFicha(String title, String summary, String url, String state, int creatorId) {
        FichaInduccionEntity entity = new FichaInduccionEntity(title, summary, url, estado(state), creatorId);
        entity = fichas.saveAndFlush(entity);
        return dto(entity, List.of());
    }

    @Override
    @Transactional
    public void insertarAsociaciones(int fichaId, Collection<Integer> categoryIds) {
        if (categoryIds.isEmpty()) return;
        FichaInduccionEntity ficha = fichas.getReferenceById(fichaId);
        List<FichaInduccionCategoriaEntity> links = categoryIds.stream().distinct().sorted()
                .map(id -> new FichaInduccionCategoriaEntity(ficha, categorias.getReferenceById(id))).toList();
        asociaciones.saveAll(links);
        asociaciones.flush();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Integer> categoriasDeFicha(int idFicha) { return asociaciones.idsCategoriaDeFicha(idFicha); }

    @Override
    @Transactional
    public void bloquearCategorias(Collection<Integer> ids) {
        List<Integer> ordered = ids.stream().distinct().sorted().toList();
        if (ordered.isEmpty()) return;
        if (categorias.findAllForReferenceLock(ordered).size() != ordered.size()) throw new MissingCategoryException();
    }

    @Override
    @Transactional
    public FichaDto bloquearFicha(int idFicha) {
        FichaInduccionEntity entity = fichas.findForUpdate(idFicha).orElse(null);
        return entity == null ? null : dto(entity, categoriasDe(List.of(idFicha)).getOrDefault(idFicha, List.of()));
    }

    @Override
    @Transactional
    public void actualizarFicha(int id, String title, String summary, String url, String state) {
        FichaInduccionEntity entity = fichas.findForUpdate(id).orElse(null);
        if (entity == null) return;
        entity.actualizar(title, summary, url, estado(state));
        fichas.saveAndFlush(entity);
    }

    @Override
    @Transactional
    public void reemplazarAsociaciones(int idFicha, Collection<Integer> ids) {
        asociaciones.eliminarDeFicha(idFicha);
        insertarAsociaciones(idFicha, ids);
    }

    @Override
    @Transactional
    public int borrarAsociacionesCategoria(int idCategoria) {
        return asociaciones.eliminarDeCategoria(idCategoria);
    }

    @Override
    @Transactional
    public void marcarFichasModificadas(List<Integer> fichaIds) {
        if (fichaIds.isEmpty()) return;
        fichas.findAllById(fichaIds).forEach(FichaInduccionEntity::marcarModificada);
        fichas.flush();
    }

    @Override
    @Transactional
    public int eliminarFicha(int id) {
        FichaInduccionEntity entity = fichas.findById(id).orElse(null);
        if (entity == null) return 0;
        fichas.delete(entity);
        fichas.flush();
        return 1;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Integer, List<CategoriaDto>> categoriasDe(Collection<Integer> fichaIds) {
        if (fichaIds.isEmpty()) return Map.of();
        List<Integer> ids = fichaIds.stream().distinct().toList();
        Map<Integer, List<CategoriaDto>> result = new LinkedHashMap<>();
        asociaciones.categoriasDeFichas(ids).forEach(link -> result
                .computeIfAbsent(link.getId().getIdFicha(), ignored -> new ArrayList<>())
                .add(dto(link.getCategoria())));
        return result;
    }

    private Map<Integer, FichaInduccionEntity> fichaPorId(List<FichaInduccionEntity> rows) {
        Map<Integer, FichaInduccionEntity> result = new HashMap<>();
        rows.forEach(row -> result.put(row.getIdFicha(), row));
        return result;
    }

    private FichaDto dto(FichaInduccionEntity ficha, List<CategoriaDto> categories) {
        return new FichaDto(ficha.getIdFicha(), ficha.getTitulo(), ficha.getBajadaResumen(), List.copyOf(categories),
                ficha.getUrlManualExterno(), ficha.getEstadoFicha().name(), ficha.getFechaCreacion(),
                ficha.getFechaUltimaModificacion());
    }

    private CategoriaDto dto(CategoriaInduccionEntity category) {
        return new CategoriaDto(category.getIdCategoriaInduccion(), category.getNombreCategoria(), category.getDescripcion());
    }

    private Estado estado(String value) { return value == null ? null : Estado.valueOf(value); }
}
