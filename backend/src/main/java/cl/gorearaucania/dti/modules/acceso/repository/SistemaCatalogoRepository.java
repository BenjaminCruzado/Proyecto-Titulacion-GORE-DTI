package cl.gorearaucania.dti.modules.acceso.repository;

import cl.gorearaucania.dti.modules.acceso.dto.SistemaCatalogoDto;
import java.util.List;
import java.util.stream.Collectors;
import cl.gorearaucania.dti.common.persistence.JpaQueryExecutor;
import org.springframework.stereotype.Repository;

@Repository
public class SistemaCatalogoRepository {
    private final JpaQueryExecutor jpa;

    public SistemaCatalogoRepository(JpaQueryExecutor jpa) {
        this.jpa = jpa;
    }

    public List<SistemaCatalogoDto> buscarPorCodigos(List<String> codigos) {
        if (codigos.isEmpty()) return List.of();
        String placeholders = codigos.stream().map(ignored -> "?").collect(Collectors.joining(","));
        return jpa.query("""
                SELECT id_sistema, codigo_catalogo, grupo, subgrupo, nombre_sistema,
                       descripcion, estado::text AS estado_sistema,
                       (grupo = 'Carpetas compartidas en Drive') AS es_carpeta_compartida
                FROM public.sistema_institucional
                WHERE codigo_catalogo IN (%s)
                ORDER BY grupo, subgrupo NULLS FIRST, nombre_sistema, id_sistema
                """.formatted(placeholders), (rs, rowNum) -> new SistemaCatalogoDto(
                rs.getInt("id_sistema"), rs.getString("codigo_catalogo"), rs.getString("grupo"),
                rs.getString("subgrupo"), rs.getString("nombre_sistema"), rs.getString("descripcion"),
                rs.getString("estado_sistema"), rs.getBoolean("es_carpeta_compartida")), codigos.toArray());
    }

    public List<SistemaCatalogoDto> listarMethasys() {
        return jpa.query("""
                SELECT id_sistema, codigo_catalogo, grupo, subgrupo, nombre_sistema,
                       descripcion, estado::text AS estado_sistema,
                       (grupo = 'Carpetas compartidas en Drive') AS es_carpeta_compartida
                FROM public.sistema_institucional
                WHERE LOWER(BTRIM(grupo)) = LOWER(?)
                ORDER BY grupo, subgrupo NULLS FIRST, nombre_sistema, id_sistema
                """, (rs, rowNum) -> new SistemaCatalogoDto(
                rs.getInt("id_sistema"), rs.getString("codigo_catalogo"), rs.getString("grupo"),
                rs.getString("subgrupo"), rs.getString("nombre_sistema"), rs.getString("descripcion"),
                rs.getString("estado_sistema"), rs.getBoolean("es_carpeta_compartida")), "Methasys");
    }
}
