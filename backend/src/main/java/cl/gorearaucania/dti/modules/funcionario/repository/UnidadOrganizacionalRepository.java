package cl.gorearaucania.dti.modules.funcionario.repository;

import cl.gorearaucania.dti.modules.funcionario.entity.UnidadOrganizacionalEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UnidadOrganizacionalRepository extends JpaRepository<UnidadOrganizacionalEntity, Integer> {
    @Query(value = """
            SELECT u.id_unidad_org AS "idUnidad", u.nombre_unidad_org AS "nombre",
                   u.tipo_nivel::text AS "tipoNivel", u.sigla AS "sigla",
                   u.id_unidad_org_padre AS "idUnidadPadre"
            FROM public.unidad_organizacional u
            ORDER BY u.nombre_unidad_org
            """, nativeQuery = true)
    List<UnidadOrganizacionalProjection> findAllProjections();

    @Query(value = """
            SELECT u.id_unidad_org AS "idUnidad", u.nombre_unidad_org AS "nombre",
                   u.tipo_nivel::text AS "tipoNivel", u.sigla AS "sigla",
                   u.id_unidad_org_padre AS "idUnidadPadre"
            FROM public.unidad_organizacional u
            WHERE u.tipo_nivel::text = :tipoNivel
            ORDER BY u.nombre_unidad_org
            """, nativeQuery = true)
    List<UnidadOrganizacionalProjection> findAllByTipoNivel(@Param("tipoNivel") String tipoNivel);

    @Query(value = """
            SELECT u.id_unidad_org AS "idUnidad", u.nombre_unidad_org AS "nombre",
                   u.tipo_nivel::text AS "tipoNivel", u.sigla AS "sigla",
                   u.id_unidad_org_padre AS "idUnidadPadre"
            FROM public.unidad_organizacional u
            WHERE u.tipo_nivel::text NOT IN ('División', 'Departamento', 'Unidad', 'Sección', 'Unidad de Control')
            ORDER BY u.nombre_unidad_org
            """, nativeQuery = true)
    List<UnidadOrganizacionalProjection> findAllOtras();

    @Query(value = """
            SELECT u.id_unidad_org AS "idUnidad", u.nombre_unidad_org AS "nombre",
                   u.tipo_nivel::text AS "tipoNivel", u.sigla AS "sigla",
                   u.id_unidad_org_padre AS "idUnidadPadre"
            FROM public.unidad_organizacional u
            WHERE u.id_unidad_org_padre = :idPadre
            ORDER BY u.nombre_unidad_org
            """, nativeQuery = true)
    List<UnidadOrganizacionalProjection> findHijas(@Param("idPadre") Integer idPadre);

    @Query(value = """
            SELECT u.id_unidad_org AS "idUnidad", u.nombre_unidad_org AS "nombre",
                   u.tipo_nivel::text AS "tipoNivel", u.sigla AS "sigla",
                   u.id_unidad_org_padre AS "idUnidadPadre"
            FROM public.unidad_organizacional u
            WHERE u.id_unidad_org_padre = :idPadre AND u.tipo_nivel::text = :tipoNivel
            ORDER BY u.nombre_unidad_org
            """, nativeQuery = true)
    List<UnidadOrganizacionalProjection> findHijasByTipoNivel(
            @Param("idPadre") Integer idPadre, @Param("tipoNivel") String tipoNivel);
}
