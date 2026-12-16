package cl.gorearaucania.dti.modules.acceso.repository;

import cl.gorearaucania.dti.modules.acceso.dto.GrupoCorreoCatalogoDto;
import java.util.List;
import java.util.stream.Collectors;
import cl.gorearaucania.dti.common.persistence.JpaQueryExecutor;
import org.springframework.stereotype.Repository;

@Repository
public class GrupoCorreoCatalogoRepository {
    private final JpaQueryExecutor jpa;

    public GrupoCorreoCatalogoRepository(JpaQueryExecutor jpa) {
        this.jpa = jpa;
    }

    public List<GrupoCorreoCatalogoDto> buscarPorCorreosExactos(List<String> correos) {
        if (correos.isEmpty()) return List.of();
        String placeholders = correos.stream().map(ignored -> "LOWER(?)").collect(Collectors.joining(","));
        return jpa.query("""
                SELECT id_grupo_correo, nombre, correo
                FROM public.grupo_correo
                WHERE LOWER(correo) IN (%s)
                ORDER BY correo, nombre, id_grupo_correo
                """.formatted(placeholders), (rs, rowNum) -> new GrupoCorreoCatalogoDto(
                rs.getInt("id_grupo_correo"), rs.getString("nombre"), rs.getString("correo")), correos.toArray());
    }

    public List<GrupoCorreoCatalogoDto> listarCatalogoCompleto() {
        return jpa.query("""
                SELECT id_grupo_correo, nombre, correo
                FROM public.grupo_correo
                ORDER BY correo, nombre, id_grupo_correo
                """, (rs, rowNum) -> new GrupoCorreoCatalogoDto(
                rs.getInt("id_grupo_correo"), rs.getString("nombre"), rs.getString("correo")));
    }
}
