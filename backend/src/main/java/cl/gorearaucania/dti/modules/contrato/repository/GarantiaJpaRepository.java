package cl.gorearaucania.dti.modules.contrato.repository;

import cl.gorearaucania.dti.modules.contrato.entity.GarantiaEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GarantiaJpaRepository extends JpaRepository<GarantiaEntity, Integer> {
    List<GarantiaEntity> findByContrato_IdOrderByFechaVencimientoAscIdAsc(Integer contratoId);
}
