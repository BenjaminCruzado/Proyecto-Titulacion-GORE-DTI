package cl.gorearaucania.dti.modules.contrato.repository;

import cl.gorearaucania.dti.modules.contrato.entity.CatTipoContratoEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface CatTipoContratoJpaRepository extends JpaRepository<CatTipoContratoEntity, Integer> {
    @Query("select t from CatTipoContratoEntity t where t.activo = true order by t.nombre")
    List<CatTipoContratoEntity> findAllActivosOrdenados();
}
