package cl.gorearaucania.dti.modules.contrato.repository;

import jakarta.persistence.EntityManager;
import cl.gorearaucania.dti.common.persistence.JpaQueryExecutor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;

/** Compatibility type for the native-query API previously used by Module 3. */
@Component
public class JpaNativeQueryExecutor extends JpaQueryExecutor {
    public JpaNativeQueryExecutor(EntityManager entityManager, PlatformTransactionManager transactionManager) {
        super(entityManager, transactionManager);
    }
}
