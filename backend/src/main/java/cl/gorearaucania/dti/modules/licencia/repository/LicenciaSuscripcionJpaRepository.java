package cl.gorearaucania.dti.modules.licencia.repository;

import cl.gorearaucania.dti.modules.licencia.entity.LicenciaSuscripcionEntity;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LicenciaSuscripcionJpaRepository extends JpaRepository<LicenciaSuscripcionEntity, Integer> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from LicenciaSuscripcionEntity l where l.idLicencia = :id")
    Optional<LicenciaSuscripcionEntity> findByIdForUpdate(@Param("id") Integer id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from LicenciaSuscripcionEntity l where l.activa = true order by l.idLicencia")
    List<LicenciaSuscripcionEntity> findActiveForUpdate();

    @Query("select l.idLicencia from LicenciaSuscripcionEntity l where l.activa = true order by l.idLicencia")
    List<Integer> findActiveIds();
}
