package cl.gorearaucania.dti.modules.induccion.repository;

import cl.gorearaucania.dti.modules.induccion.entity.FichaInduccionEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

public interface FichaInduccionJpaRepository extends JpaRepository<FichaInduccionEntity, Integer> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select f from FichaInduccionEntity f where f.idFicha = :id")
    Optional<FichaInduccionEntity> findForUpdate(@Param("id") int id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select f from FichaInduccionEntity f
            where exists (
                select a from FichaInduccionCategoriaEntity a
                where a.ficha = f and a.categoria.idCategoriaInduccion = :categoriaId
            )
            order by f.idFicha
            """)
    List<FichaInduccionEntity> findByCategoriaForUpdate(@Param("categoriaId") int categoriaId);

    @Query("""
            select f from FichaInduccionEntity f
            where exists (
                select a from FichaInduccionCategoriaEntity a
                where a.ficha = f and a.categoria.idCategoriaInduccion = :categoriaId
            )
            order by f.idFicha
            """)
    List<FichaInduccionEntity> findByCategoria(@Param("categoriaId") int categoriaId);

    @Query("""
            select f.idFicha from FichaInduccionEntity f
            where (:texto = '' or lower(f.titulo) like concat('%', lower(:texto), '%')
                   or lower(f.bajadaResumen) like concat('%', lower(:texto), '%'))
              and (:filtrarCategoria = false or exists (
                   select a from FichaInduccionCategoriaEntity a
                   where a.ficha = f and a.categoria.idCategoriaInduccion = :categoriaId
              ))
              and (:sinCategoria = false or not exists (
                   select a from FichaInduccionCategoriaEntity a where a.ficha = f
              ))
              and (:filtrarEstado = false or f.estadoFicha = :estado)
            order by lower(f.titulo), f.idFicha
            """)
    List<Integer> buscarIds(@Param("texto") String texto,
                            @Param("filtrarCategoria") boolean filtrarCategoria,
                            @Param("categoriaId") Integer categoriaId,
                            @Param("sinCategoria") boolean sinCategoria,
                            @Param("filtrarEstado") boolean filtrarEstado,
                            @Param("estado") FichaInduccionEntity.Estado estado,
                            Pageable pageable);

    @Query("""
            select count(f) from FichaInduccionEntity f
            where (:texto = '' or lower(f.titulo) like concat('%', lower(:texto), '%')
                   or lower(f.bajadaResumen) like concat('%', lower(:texto), '%'))
              and (:filtrarCategoria = false or exists (
                   select a from FichaInduccionCategoriaEntity a
                   where a.ficha = f and a.categoria.idCategoriaInduccion = :categoriaId
              ))
              and (:sinCategoria = false or not exists (
                   select a from FichaInduccionCategoriaEntity a where a.ficha = f
              ))
              and (:filtrarEstado = false or f.estadoFicha = :estado)
            """)
    long contar(@Param("texto") String texto,
                @Param("filtrarCategoria") boolean filtrarCategoria,
                @Param("categoriaId") Integer categoriaId,
                @Param("sinCategoria") boolean sinCategoria,
                @Param("filtrarEstado") boolean filtrarEstado,
                @Param("estado") FichaInduccionEntity.Estado estado);
}
