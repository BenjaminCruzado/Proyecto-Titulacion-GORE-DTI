package cl.gorearaucania.dti.modules.licencia.repository;

import cl.gorearaucania.dti.modules.licencia.entity.ProveedorLicenciaEntity;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProveedorLicenciaJpaRepository extends JpaRepository<ProveedorLicenciaEntity, Integer> {
    @Query(value = """
            select exists(select 1 from public.proveedor
              where regexp_replace(upper(btrim(rut_proveedor)), '[.[:space:]]', '', 'g') = :rut)
            """, nativeQuery = true)
    boolean existsRutNormalizado(@Param("rut") String rut);

    Optional<ProveedorLicenciaEntity> findByRutProveedor(String rut);
}
