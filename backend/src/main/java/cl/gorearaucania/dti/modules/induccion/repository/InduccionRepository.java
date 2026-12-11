package cl.gorearaucania.dti.modules.induccion.repository;

import cl.gorearaucania.dti.modules.induccion.dto.InduccionDtos.CategoriaDto;
import cl.gorearaucania.dti.modules.induccion.dto.InduccionDtos.FichaDto;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Repository;

@Repository
public class InduccionRepository {
    private final JdbcTemplate jdbc;

    public InduccionRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public List<CategoriaDto> categorias(boolean soloPublicadas) {
        String sql = """
                SELECT c.id_categoria_induccion, c.nombre_categoria, c.descripcion
                FROM public.categoria_induccion c
                %s
                ORDER BY lower(c.nombre_categoria), c.id_categoria_induccion
                """.formatted(soloPublicadas ? "WHERE c.activo AND EXISTS (" +
                "SELECT 1 FROM public.ficha_induccion_categoria fc " +
                "JOIN public.ficha_induccion f ON f.id_ficha=fc.id_ficha " +
                "WHERE fc.id_categoria_induccion=c.id_categoria_induccion AND f.estado_ficha='Publicado')" : "");
        return jdbc.query(sql, CATEGORY_ROW);
    }

    public CategoriaDto findCategoria(int id) {
        return jdbc.query("""
                SELECT id_categoria_induccion, nombre_categoria, descripcion
                FROM public.categoria_induccion WHERE id_categoria_induccion=?
                """, CATEGORY_ROW, id).stream().findFirst().orElse(null);
    }

    public CategoriaDto findCategoriaNormalizada(String normalizada) {
        return jdbc.query("""
                SELECT id_categoria_induccion, nombre_categoria, descripcion
                FROM public.categoria_induccion
                WHERE lower(normalize(regexp_replace(btrim(nombre_categoria), '[[:space:]]+', ' ', 'g'), NFC))
                    = lower(normalize(?, NFC))
                """, CATEGORY_ROW, normalizada).stream().findFirst().orElse(null);
    }

    public CategoriaDto insertarCategoriaSiNoExiste(String nombre) {
        List<CategoriaDto> inserted = jdbc.query("""
                INSERT INTO public.categoria_induccion(nombre_categoria)
                VALUES (?) ON CONFLICT DO NOTHING
                RETURNING id_categoria_induccion, nombre_categoria, descripcion
                """, CATEGORY_ROW, nombre);
        return inserted.isEmpty() ? null : inserted.getFirst();
    }

    public CategoriaDto renombrarCategoria(int id, String nombre) {
        return jdbc.query("""
                UPDATE public.categoria_induccion SET nombre_categoria=?
                WHERE id_categoria_induccion=?
                RETURNING id_categoria_induccion, nombre_categoria, descripcion
                """, CATEGORY_ROW, nombre, id).stream().findFirst().orElse(null);
    }

    public CategoriaDto bloquearCategoria(int id) {
        return jdbc.query("""
                SELECT id_categoria_induccion, nombre_categoria, descripcion
                FROM public.categoria_induccion
                WHERE id_categoria_induccion=? FOR UPDATE
                """, CATEGORY_ROW, id).stream().findFirst().orElse(null);
    }

    public int eliminarCategoriaVacia(int id) {
        return jdbc.update("DELETE FROM public.categoria_induccion WHERE id_categoria_induccion=?", id);
    }

    public List<FichaAsociadaBase> bloquearFichasAsociadas(int idCategoria) {
        return fichasAsociadas(idCategoria, true);
    }

    public List<FichaAsociadaBase> fichasAsociadas(int idCategoria) {
        return fichasAsociadas(idCategoria, false);
    }

    private List<FichaAsociadaBase> fichasAsociadas(int idCategoria, boolean lock) {
        String lockClause = lock ? "FOR UPDATE OF f" : "";
        return jdbc.query("""
                SELECT f.id_ficha, f.titulo, f.bajada_resumen, f.url_manual_externo,
                       f.estado_ficha::text estado_ficha, f.fecha_creacion, f.fecha_ultima_modificacion
                FROM public.ficha_induccion f
                WHERE EXISTS (
                    SELECT 1 FROM public.ficha_induccion_categoria fc
                    WHERE fc.id_ficha=f.id_ficha AND fc.id_categoria_induccion=?
                )
                ORDER BY f.id_ficha
                %s
                """.formatted(lockClause), (rs, row) -> new FichaAsociadaBase(rs.getInt("id_ficha"), rs.getString("titulo"),
                rs.getString("bajada_resumen"), rs.getString("url_manual_externo"), rs.getString("estado_ficha"),
                rs.getObject("fecha_creacion", OffsetDateTime.class),
                rs.getObject("fecha_ultima_modificacion", OffsetDateTime.class)), idCategoria);
    }

    public void bloquearAsociacionesDeFichas(Collection<Integer> fichaIds) {
        if (fichaIds.isEmpty()) return;
        String placeholders = String.join(",", fichaIds.stream().map(ignored -> "?").toList());
        jdbc.query("""
                SELECT id_ficha,id_categoria_induccion FROM public.ficha_induccion_categoria
                WHERE id_ficha IN (%s) ORDER BY id_ficha,id_categoria_induccion FOR UPDATE
                """.formatted(placeholders), rs -> {}, fichaIds.toArray());
    }

    public List<FichaDto> fichas(String q, Integer categoriaId, boolean sinCategoria,
                                 String estado, int page, int size) {
        QueryFilter filter = filter(q, categoriaId, sinCategoria, estado);
        String sql = """
                SELECT f.id_ficha, f.titulo, f.bajada_resumen, f.url_manual_externo,
                       f.estado_ficha::text estado_ficha, f.fecha_creacion, f.fecha_ultima_modificacion
                FROM public.ficha_induccion f
                WHERE %s
                ORDER BY lower(f.titulo), f.id_ficha
                LIMIT ? OFFSET ?
                """.formatted(filter.where());
        List<Object> args = new ArrayList<>(filter.args()); args.add(size); args.add((long) page * size);
        List<FichaBase> rows = jdbc.query(sql, FICHA_ROW, args.toArray());
        Map<Integer, List<CategoriaDto>> categories = categoriasDe(rows.stream().map(FichaBase::idFicha).toList());
        return rows.stream().map(row -> row.dto(categories.getOrDefault(row.idFicha(), List.of()))).toList();
    }

    public long contarFichas(String q, Integer categoriaId, boolean sinCategoria, String estado) {
        QueryFilter filter = filter(q, categoriaId, sinCategoria, estado);
        Long total = jdbc.queryForObject("SELECT count(*) FROM public.ficha_induccion f WHERE " + filter.where(),
                Long.class, filter.args().toArray());
        return total == null ? 0 : total;
    }

    public FichaDto ficha(int id) {
        List<FichaBase> rows = jdbc.query("""
                SELECT f.id_ficha, f.titulo, f.bajada_resumen, f.url_manual_externo,
                       f.estado_ficha::text estado_ficha, f.fecha_creacion, f.fecha_ultima_modificacion
                FROM public.ficha_induccion f WHERE f.id_ficha=?
                """, FICHA_ROW, id);
        if (rows.isEmpty()) return null;
        return rows.getFirst().dto(categoriasDe(List.of(id)).getOrDefault(id, List.of()));
    }

    public FichaDto insertarFicha(String title, String summary, String url, String state, int creatorId) {
        return jdbc.query("""
                INSERT INTO public.ficha_induccion(
                    titulo,bajada_resumen,url_manual_externo,estado_ficha,id_funcionario_ti_creador,
                    fecha_ultima_modificacion
                ) VALUES (?,?,?,CAST(? AS public.ficha_estado),?,now())
                RETURNING id_ficha,titulo,bajada_resumen,url_manual_externo,
                          estado_ficha::text estado_ficha,fecha_creacion,fecha_ultima_modificacion
                """, FICHA_ROW, title, summary, url, state, creatorId).getFirst().dto(List.of());
    }

    public void insertarAsociaciones(int fichaId, Collection<Integer> categoryIds) {
        if (categoryIds.isEmpty()) return;
        jdbc.batchUpdate("""
                INSERT INTO public.ficha_induccion_categoria(id_ficha,id_categoria_induccion) VALUES (?,?)
                """, categoryIds, categoryIds.size(), (ps, id) -> { ps.setInt(1, fichaId); ps.setInt(2, id); });
    }

    public List<Integer> categoriasDeFicha(int idFicha) {
        return jdbc.query("""
                SELECT id_categoria_induccion FROM public.ficha_induccion_categoria
                WHERE id_ficha=? ORDER BY id_categoria_induccion
                """, (rs, row) -> rs.getInt(1), idFicha);
    }

    public void bloquearCategorias(Collection<Integer> ids) {
        if (ids.isEmpty()) return;
        List<Integer> ordered = ids.stream().distinct().sorted().toList();
        String placeholders = String.join(",", ordered.stream().map(ignored -> "?").toList());
        List<Integer> found = jdbc.query("""
                SELECT id_categoria_induccion FROM public.categoria_induccion
                WHERE id_categoria_induccion IN (%s) ORDER BY id_categoria_induccion FOR KEY SHARE
                """.formatted(placeholders), (rs, row) -> rs.getInt(1), ordered.toArray());
        if (found.size() != ordered.size()) throw new MissingCategoryException();
    }

    public FichaDto bloquearFicha(int idFicha) {
        List<FichaBase> rows = jdbc.query("""
                SELECT id_ficha,titulo,bajada_resumen,url_manual_externo,
                       estado_ficha::text estado_ficha,fecha_creacion,fecha_ultima_modificacion
                FROM public.ficha_induccion WHERE id_ficha=? FOR UPDATE
                """, FICHA_ROW, idFicha);
        if (rows.isEmpty()) return null;
        return rows.getFirst().dto(categoriasDeFicha(idFicha).stream().map(this::findCategoria)
                .filter(java.util.Objects::nonNull).toList());
    }

    public void actualizarFicha(int id, String title, String summary, String url, String state) {
        jdbc.update("""
                UPDATE public.ficha_induccion SET titulo=?,bajada_resumen=?,url_manual_externo=?,
                    estado_ficha=CAST(? AS public.ficha_estado),fecha_ultima_modificacion=now()
                WHERE id_ficha=?
                """, title, summary, url, state, id);
    }

    public void reemplazarAsociaciones(int idFicha, Collection<Integer> ids) {
        jdbc.update("DELETE FROM public.ficha_induccion_categoria WHERE id_ficha=?", idFicha);
        insertarAsociaciones(idFicha, ids);
    }

    public int borrarAsociacionesCategoria(int idCategoria) {
        return jdbc.update("DELETE FROM public.ficha_induccion_categoria WHERE id_categoria_induccion=?", idCategoria);
    }

    public void marcarFichasModificadas(List<Integer> fichaIds) {
        if (fichaIds.isEmpty()) return;
        String placeholders = String.join(",", fichaIds.stream().map(ignored -> "?").toList());
        jdbc.update("UPDATE public.ficha_induccion SET fecha_ultima_modificacion=now() WHERE id_ficha IN (" + placeholders + ")",
                fichaIds.toArray());
    }

    public int eliminarFicha(int id) { return jdbc.update("DELETE FROM public.ficha_induccion WHERE id_ficha=?", id); }

    public Map<Integer, List<CategoriaDto>> categoriasDe(Collection<Integer> fichaIds) {
        if (fichaIds.isEmpty()) return Map.of();
        String placeholders = String.join(",", fichaIds.stream().map(ignored -> "?").toList());
        Map<Integer, List<CategoriaDto>> result = new HashMap<>();
        jdbc.query("""
                SELECT fc.id_ficha,c.id_categoria_induccion,c.nombre_categoria,c.descripcion
                FROM public.ficha_induccion_categoria fc
                JOIN public.categoria_induccion c ON c.id_categoria_induccion=fc.id_categoria_induccion
                WHERE fc.id_ficha IN (%s)
                ORDER BY fc.id_ficha,lower(c.nombre_categoria),c.id_categoria_induccion
                """.formatted(placeholders), (RowCallbackHandler) rs -> {
                    try {
                        result.computeIfAbsent(rs.getInt("id_ficha"), ignored -> new ArrayList<>()).add(category(rs));
                    } catch (SQLException ex) { throw new org.springframework.jdbc.UncategorizedSQLException("Read induction categories", "", ex); }
                }, fichaIds.toArray());
        return result;
    }

    private QueryFilter filter(String q, Integer categoryId, boolean unclassified, String state) {
        List<String> where = new ArrayList<>(); List<Object> args = new ArrayList<>();
        if (q != null && !q.isBlank()) {
            where.add("(f.titulo ILIKE ? OR f.bajada_resumen ILIKE ?)");
            String term = "%" + q.strip() + "%"; args.add(term); args.add(term);
        }
        if (categoryId != null) {
            where.add("EXISTS (SELECT 1 FROM public.ficha_induccion_categoria fc WHERE fc.id_ficha=f.id_ficha AND fc.id_categoria_induccion=?)");
            args.add(categoryId);
        }
        if (unclassified) where.add("NOT EXISTS (SELECT 1 FROM public.ficha_induccion_categoria fc WHERE fc.id_ficha=f.id_ficha)");
        if (state != null) { where.add("f.estado_ficha=CAST(? AS public.ficha_estado)"); args.add(state); }
        return new QueryFilter(where.isEmpty() ? "TRUE" : String.join(" AND ", where), args);
    }

    private static CategoriaDto category(ResultSet rs) throws SQLException {
        return new CategoriaDto(rs.getInt("id_categoria_induccion"), rs.getString("nombre_categoria"), rs.getString("descripcion"));
    }

    private static final RowMapper<CategoriaDto> CATEGORY_ROW = (rs, row) -> category(rs);
    private static final RowMapper<FichaBase> FICHA_ROW = (rs, row) -> new FichaBase(
            rs.getInt("id_ficha"), rs.getString("titulo"), rs.getString("bajada_resumen"),
            rs.getString("url_manual_externo"), rs.getString("estado_ficha"),
            rs.getObject("fecha_creacion", OffsetDateTime.class),
            rs.getObject("fecha_ultima_modificacion", OffsetDateTime.class));

    public record FichaAsociadaBase(int idFicha, String titulo, String bajadaResumen, String url,
                                    String estado, OffsetDateTime fechaCreacion, OffsetDateTime fechaModificacion) {}
    private record FichaBase(int idFicha, String titulo, String bajadaResumen, String url, String estado,
                             OffsetDateTime fechaCreacion, OffsetDateTime fechaModificacion) {
        FichaDto dto(List<CategoriaDto> categories) {
            return new FichaDto(idFicha, titulo, bajadaResumen, categories, url, estado, fechaCreacion, fechaModificacion);
        }
    }
    private record QueryFilter(String where, List<Object> args) {}

    public static final class MissingCategoryException extends RuntimeException {}
}
