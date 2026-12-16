package cl.gorearaucania.dti.modules.licencia.repository;

import cl.gorearaucania.dti.modules.licencia.entity.HistorialLicenciaEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface HistorialLicenciaJpaRepository extends JpaRepository<HistorialLicenciaEntity, Integer> {
    long countByLicencia_IdLicencia(Integer licenciaId);
}
