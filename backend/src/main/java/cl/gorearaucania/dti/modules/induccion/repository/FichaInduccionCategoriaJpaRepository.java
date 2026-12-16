package cl.gorearaucania.dti.modules.induccion.repository;

import cl.gorearaucania.dti.modules.induccion.entity.FichaInduccionCategoriaEntity;
import cl.gorearaucania.dti.modules.induccion.entity.FichaInduccionCategoriaId;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

public interface FichaInduccionCategoriaJpaRepository extends JpaRepository<FichaInduccionCategoriaEntity, FichaInduccionCategoriaId> {
    @Query("""
            select a from FichaInduccionCategoriaEntity a join fetch a.categoria c
            where a.ficha.idFicha = :fichaId
            order by lower(c.nombreCategoria), c.idCategoriaInduccion
            """)
    List<FichaInduccionCategoriaEntity> categoriasDeFicha(@Param("fichaId") int fichaId);

    @Query("""
            select a.id.idCategoriaInduccion from FichaInduccionCategoriaEntity a
            where a.id.idFicha = :fichaId order by a.id.idCategoriaInduccion
            """)
    List<Integer> idsCategoriaDeFicha(@Param("fichaId") int fichaId);

    @Query("""
            select a from FichaInduccionCategoriaEntity a join fetch a.categoria c
            where a.ficha.idFicha in :fichaIds
            order by a.ficha.idFicha, lower(c.nombreCategoria), c.idCategoriaInduccion
            """)
    List<FichaInduccionCategoriaEntity> categoriasDeFichas(@Param("fichaIds") Collection<Integer> fichaIds);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select a from FichaInduccionCategoriaEntity a
            where a.ficha.idFicha in :fichaIds
            order by a.id.idFicha, a.id.idCategoriaInduccion
            """)
    List<FichaInduccionCategoriaEntity> bloquearAsociaciones(@Param("fichaIds") Collection<Integer> fichaIds);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from FichaInduccionCategoriaEntity a where a.ficha.idFicha = :fichaId")
    int eliminarDeFicha(@Param("fichaId") int fichaId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from FichaInduccionCategoriaEntity a where a.categoria.idCategoriaInduccion = :categoriaId")
    int eliminarDeCategoria(@Param("categoriaId") int categoriaId);
}
