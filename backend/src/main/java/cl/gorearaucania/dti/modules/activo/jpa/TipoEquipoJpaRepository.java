package cl.gorearaucania.dti.modules.activo.jpa;

import cl.gorearaucania.dti.modules.activo.entity.TipoEquipoEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TipoEquipoJpaRepository extends JpaRepository<TipoEquipoEntity, Integer> {}
