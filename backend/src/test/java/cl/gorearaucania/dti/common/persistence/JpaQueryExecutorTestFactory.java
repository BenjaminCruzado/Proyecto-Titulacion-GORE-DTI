package cl.gorearaucania.dti.common.persistence;

import java.util.Map;
import javax.sql.DataSource;
import jakarta.persistence.EntityManagerFactory;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.SharedEntityManagerCreator;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.transaction.PlatformTransactionManager;

public final class JpaQueryExecutorTestFactory {
    private JpaQueryExecutorTestFactory() { }

    public static Context create(DataSource dataSource) {
        LocalContainerEntityManagerFactoryBean factory = new LocalContainerEntityManagerFactoryBean();
        factory.setDataSource(dataSource);
        factory.setPackagesToScan("cl.gorearaucania.dti");
        factory.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
        factory.setJpaPropertyMap(Map.of("hibernate.hbm2ddl.auto", "none", "hibernate.show_sql", "false"));
        factory.afterPropertiesSet();
        EntityManagerFactory entityManagerFactory = factory.getObject();
        JpaTransactionManager transactionManager = new JpaTransactionManager(entityManagerFactory);
        JpaQueryExecutor executor = new JpaQueryExecutor(SharedEntityManagerCreator.createSharedEntityManager(entityManagerFactory), transactionManager);
        return new Context(executor, transactionManager, factory);
    }

    public record Context(JpaQueryExecutor executor, PlatformTransactionManager transactionManager,
                          LocalContainerEntityManagerFactoryBean factory) implements AutoCloseable {
        @Override public void close() { factory.destroy(); }
    }
}