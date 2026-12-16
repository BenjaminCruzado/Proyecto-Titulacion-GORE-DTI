package cl.gorearaucania.dti.modules.activo.jpa;

import cl.gorearaucania.dti.modules.activo.entity.HistorialActivoEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface HistorialActivoJpaRepository extends JpaRepository<HistorialActivoEntity, Integer> {}
