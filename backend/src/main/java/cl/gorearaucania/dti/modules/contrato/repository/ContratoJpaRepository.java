package cl.gorearaucania.dti.modules.contrato.repository;

import cl.gorearaucania.dti.modules.contrato.entity.ContratoEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ContratoJpaRepository extends JpaRepository<ContratoEntity, Integer> {
    List<ContratoEntity> findByLicitacion_IdOrderByIdAsc(Integer licitacionId);
    List<ContratoEntity> findByContratoOrigen_IdOrderByFechaInicioAscIdAsc(Integer contratoOrigenId);
}
