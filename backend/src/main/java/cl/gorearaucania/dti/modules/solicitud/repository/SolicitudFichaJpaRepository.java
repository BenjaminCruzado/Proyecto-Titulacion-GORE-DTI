package cl.gorearaucania.dti.modules.solicitud.repository;

import cl.gorearaucania.dti.modules.solicitud.entity.SolicitudFichaEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SolicitudFichaJpaRepository extends JpaRepository<SolicitudFichaEntity, Integer> {
}
