package cl.gorearaucania.dti.modules.activo.jpa;

import cl.gorearaucania.dti.modules.activo.entity.CatProcesadorEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CatProcesadorJpaRepository extends JpaRepository<CatProcesadorEntity, Integer> {}
