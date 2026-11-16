package cl.gorearaucania.dti.modules.funcionario.repository;

import cl.gorearaucania.dti.modules.funcionario.entity.FuncionarioEntity;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;

public interface FuncionarioRepository extends JpaRepository<FuncionarioEntity, Integer>,
        JpaSpecificationExecutor<FuncionarioEntity> {
    @Query(value = "SELECT EXISTS (SELECT 1 FROM public.funcionario WHERE REGEXP_REPLACE(UPPER(rut), '[^0-9K]', '', 'g') = REGEXP_REPLACE(UPPER(:rut), '[^0-9K]', '', 'g'))", nativeQuery = true)
    boolean existeRutExacto(@Param("rut") String rut);

    @Query(value = "SELECT EXISTS (SELECT 1 FROM public.funcionario WHERE LOWER(correo_institucional) = LOWER(:correo))", nativeQuery = true)
    boolean existeCorreoInstitucional(@Param("correo") String correo);

    Optional<FuncionarioEntity> findByCorreoInstitucionalIgnoreCase(String correoInstitucional);

    @Override
    @EntityGraph(attributePaths = {"unidadOrganizacional", "unidadOrganizacional.unidadPadre"})
    Page<FuncionarioEntity> findAll(Specification<FuncionarioEntity> spec, Pageable pageable);

    @Query(value = """
            SELECT f.*
            FROM public.funcionario f
            WHERE NOT EXISTS (
                SELECT 1
                FROM regexp_split_to_table(:q, ' +') AS search_token(token)
                WHERE search_token.token <> ''
                  AND POSITION(LOWER(search_token.token) IN TRANSLATE(LOWER(CONCAT_WS(' ',
                      NULLIF(BTRIM(f.primer_nombre), ''),
                      NULLIF(BTRIM(f.segundo_nombre), ''),
                      NULLIF(BTRIM(f.primer_apellido), ''),
                      NULLIF(BTRIM(f.segundo_apellido), ''))), 'áéíóúüñ', 'aeiouun')) = 0
                  AND POSITION(LOWER(search_token.token) IN LOWER(COALESCE(f.rut, ''))) = 0
            )
            ORDER BY f.primer_apellido, f.primer_nombre, f.id_funcionario
            """,
            countQuery = """
            SELECT COUNT(*)
            FROM public.funcionario f
            WHERE NOT EXISTS (
                SELECT 1
                FROM regexp_split_to_table(:q, ' +') AS search_token(token)
                WHERE search_token.token <> ''
                  AND POSITION(LOWER(search_token.token) IN TRANSLATE(LOWER(CONCAT_WS(' ',
                      NULLIF(BTRIM(f.primer_nombre), ''),
                      NULLIF(BTRIM(f.segundo_nombre), ''),
                      NULLIF(BTRIM(f.primer_apellido), ''),
                      NULLIF(BTRIM(f.segundo_apellido), ''))), 'áéíóúüñ', 'aeiouun')) = 0
                  AND POSITION(LOWER(search_token.token) IN LOWER(COALESCE(f.rut, ''))) = 0
            )
            """, nativeQuery = true)
    Page<FuncionarioEntity> buscarCoincidenciasJefatura(@Param("q") String q, Pageable pageable);

    @EntityGraph(attributePaths = {"unidadOrganizacional", "unidadOrganizacional.unidadPadre", "jefeDirecto"})
    Optional<FuncionarioEntity> findWithUnidadAndJefeDirectoByIdFuncionario(Integer idFuncionario);
}
