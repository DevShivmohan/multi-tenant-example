package com.multi.tenancy.config;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jpa.autoconfigure.JpaProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;

import javax.sql.DataSource;
import java.util.HashMap;
import java.util.Map;

/**
 * Manually wires JPA's EntityManagerFactory and TransactionManager
 * to the routing DataSource so that @Transactional works correctly
 * across all tenant databases.
 */
@Configuration
@EnableTransactionManagement
public class JpaConfig {

    @Autowired
    private DataSource dataSource;   // injects the TenantDataSourceRouter

    @Autowired
    private JpaProperties jpaProperties;

    @Primary
    @Bean(name = "entityManagerFactory")
    public LocalContainerEntityManagerFactoryBean entityManagerFactory() {
        HibernateJpaVendorAdapter vendorAdapter = new HibernateJpaVendorAdapter();
        vendorAdapter.setGenerateDdl(true);
        vendorAdapter.setShowSql(true);

        LocalContainerEntityManagerFactoryBean factory =
            new LocalContainerEntityManagerFactoryBean();

        factory.setDataSource(dataSource);
        factory.setJpaVendorAdapter(vendorAdapter);
        factory.setPackagesToScan("com.multi.tenancy.entity");

        Map<String, Object> jpaPropertiesMap = new HashMap<>(jpaProperties.getProperties());
        // Ensure Hibernate schema generation works per tenant
        jpaPropertiesMap.put("hibernate.ddl.auto", "validate");
        jpaPropertiesMap.put("hibernate.format_sql", "true");

        factory.setJpaPropertyMap(jpaPropertiesMap);
        return factory;
    }

    /**
     * JpaTransactionManager participates in @Transactional boundaries.
     * Because DataSource is the routing one, each transaction
     * automatically binds to the active tenant's connection pool.
     */
    @Primary
    @Bean(name = "transactionManager")
    public PlatformTransactionManager transactionManager() {
        JpaTransactionManager txManager = new JpaTransactionManager();
        txManager.setEntityManagerFactory(entityManagerFactory().getObject());
        return txManager;
    }
}
