package cl.gorearaucania.dti.modules.induccion.repository;

import cl.gorearaucania.dti.modules.induccion.entity.CategoriaInduccionEntity;
import cl.gorearaucania.dti.modules.induccion.entity.FichaInduccionEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

public interface CategoriaInduccionJpaRepository extends JpaRepository<CategoriaInduccionEntity, Integer> {
    @Query("""
            select c from CategoriaInduccionEntity c
            where :soloPublicadas = false or (c.activo = true and exists (
                select a from FichaInduccionCategoriaEntity a
                where a.categoria = c and a.ficha.estadoFicha = :publicado
            ))
            order by lower(c.nombreCategoria), c.idCategoriaInduccion
            """)
    List<CategoriaInduccionEntity> listar(@Param("soloPublicadas") boolean soloPublicadas,
                                          @Param("publicado") FichaInduccionEntity.Estado publicado);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from CategoriaInduccionEntity c where c.idCategoriaInduccion = :id")
    Optional<CategoriaInduccionEntity> findForUpdate(@Param("id") int id);

    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("""
            select c from CategoriaInduccionEntity c
            where c.idCategoriaInduccion in :ids
            order by c.idCategoriaInduccion
            """)
    List<CategoriaInduccionEntity> findAllForReferenceLock(@Param("ids") List<Integer> ids);
}
