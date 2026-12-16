package cl.gorearaucania.dti.modules.activo.jpa;

import cl.gorearaucania.dti.modules.activo.entity.ActivoInventarioEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ActivoInventarioJpaRepository extends JpaRepository<ActivoInventarioEntity, Integer> {}
