package cl.gorearaucania.dti.modules.contrato.repository;

import cl.gorearaucania.dti.modules.contrato.entity.CatEstadoLicitacionEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface CatEstadoLicitacionJpaRepository extends JpaRepository<CatEstadoLicitacionEntity, Integer> {
    @Query("select e from CatEstadoLicitacionEntity e order by e.orden, e.nombre")
    java.util.List<CatEstadoLicitacionEntity> findAllOrdenados();
}
