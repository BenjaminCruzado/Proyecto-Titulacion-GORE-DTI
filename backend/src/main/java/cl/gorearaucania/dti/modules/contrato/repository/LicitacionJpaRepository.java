package cl.gorearaucania.dti.modules.contrato.repository;

import cl.gorearaucania.dti.modules.contrato.entity.LicitacionEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LicitacionJpaRepository extends JpaRepository<LicitacionEntity, Integer> {
    boolean existsByNumeroLicitacionId(String numeroLicitacionId);
}
