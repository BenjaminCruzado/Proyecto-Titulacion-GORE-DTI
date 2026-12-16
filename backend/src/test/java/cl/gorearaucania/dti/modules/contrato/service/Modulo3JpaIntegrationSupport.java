package cl.gorearaucania.dti.modules.contrato.service;

import cl.gorearaucania.dti.modules.contrato.repository.JpaNativeQueryExecutor;
import jakarta.persistence.EntityManagerFactory;
import java.util.Map;
import javax.sql.DataSource;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.SharedEntityManagerCreator;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.transaction.support.TransactionTemplate;

/** Minimal JPA infrastructure for PostgreSQL integration tests that own their disposable database. */
final class Modulo3JpaIntegrationSupport implements AutoCloseable {
    final EntityManagerFactory entityManagerFactory;
    final JpaTransactionManager transactionManager;
    final JpaNativeQueryExecutor queries;

    private Modulo3JpaIntegrationSupport(EntityManagerFactory entityManagerFactory) {
        this.entityManagerFactory = entityManagerFactory;
        this.transactionManager = new JpaTransactionManager(entityManagerFactory);
        this.queries = new JpaNativeQueryExecutor(
                SharedEntityManagerCreator.createSharedEntityManager(entityManagerFactory), transactionManager);
    }

    static Modulo3JpaIntegrationSupport open(DataSource dataSource) {
        var factory = new LocalContainerEntityManagerFactoryBean();
        factory.setDataSource(dataSource);
        factory.setPackagesToScan("cl.gorearaucania.dti");
        factory.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
        factory.setJpaPropertyMap(Map.of(
                "hibernate.hbm2ddl.auto", "none",
                "hibernate.dialect", "org.hibernate.dialect.PostgreSQLDialect",
                "hibernate.jdbc.time_zone", "UTC"));
        factory.afterPropertiesSet();
        return new Modulo3JpaIntegrationSupport(factory.getObject());
    }

    TransactionTemplate transactionTemplate() { return new TransactionTemplate(transactionManager); }

    @Override public void close() { entityManagerFactory.close(); }
}
