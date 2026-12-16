package cl.gorearaucania.dti.modules.activo.jpa;

import cl.gorearaucania.dti.modules.activo.entity.InterfazRedEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InterfazRedJpaRepository extends JpaRepository<InterfazRedEntity, Integer> {}
