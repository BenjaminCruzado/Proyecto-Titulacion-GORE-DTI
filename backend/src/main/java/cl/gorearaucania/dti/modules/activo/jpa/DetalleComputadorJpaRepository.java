package cl.gorearaucania.dti.modules.activo.jpa;

import cl.gorearaucania.dti.modules.activo.entity.DetalleComputadorEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DetalleComputadorJpaRepository extends JpaRepository<DetalleComputadorEntity, Integer> {}
