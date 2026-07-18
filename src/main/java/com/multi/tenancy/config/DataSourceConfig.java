package com.multi.tenancy.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import javax.sql.DataSource;
import java.util.HashMap;
import java.util.Map;

/**
 * Builds one HikariCP connection pool per tenant and registers them
 * into a TenantDataSourceRouter (AbstractRoutingDataSource).
 * <p>
 * Spring Boot's auto-configured DataSource is disabled so this one takes over.
 */
@Configuration
@EnableAutoConfiguration(exclude = {DataSourceAutoConfiguration.class})
public class DataSourceConfig {

    private static final Logger log = LoggerFactory.getLogger(DataSourceConfig.class);

    private final TenantDataSourceProperties tenantProps;

    public DataSourceConfig(TenantDataSourceProperties tenantProps) {
        this.tenantProps = tenantProps;
    }

    @Primary
    @Bean(name = "dataSource")
    public DataSource dataSource() {
        Map<Object, Object> targetDataSources = new HashMap<>();

        for (Map.Entry<String, TenantDataSourceProperties.TenantDsConfig> entry
                : tenantProps.getDatasources().entrySet()) {

            String tenantId = entry.getKey();
            TenantDataSourceProperties.TenantDsConfig cfg = entry.getValue();

            HikariDataSource ds = buildHikariDataSource(tenantId, cfg);

            // Migrate before this tenant is registered/reachable
            migrateTenant(tenantId, ds);

            targetDataSources.put(tenantId, ds);
            log.info("Registered datasource for tenant: [{}] -> {}", tenantId, cfg.getUrl());
        }

        if (targetDataSources.isEmpty()) {
            throw new IllegalStateException(
                    "No tenant datasources configured. Check tenants.datasources in application.yml"
            );
        }

        String defaultTenantKey = tenantProps.getDefaultTenant();
        if (defaultTenantKey == null || !targetDataSources.containsKey(defaultTenantKey)) {
            throw new IllegalStateException(
                    "tenants.default-tenant [" + defaultTenantKey + "] is not a registered tenant. " +
                            "Check tenants.default-tenant and tenants.datasources in application.yml"
            );
        }

        TenantDataSourceRouter router = new TenantDataSourceRouter();
        router.setTargetDataSources(targetDataSources);
        router.setDefaultTargetDataSource(targetDataSources.get(defaultTenantKey));
        router.afterPropertiesSet();

        log.info("Default tenant set to [{}]", defaultTenantKey);

        return router;
    }

    private void migrateTenant(String tenantId, DataSource ds) {
        log.info("Starting Flyway migration for tenant [{}]", tenantId);
        try {
            Flyway flyway = Flyway.configure()
                    .dataSource(ds)
                    .locations("classpath:db/migration")
                    .baselineOnMigrate(true)
                    .validateMigrationNaming(true)
                    // Postgres-specific: keep each tenant's history table isolated
                    // if you ever share a DB/schema across tenants (skip if one DB per tenant)
                    .schemas("public")
                    .defaultSchema("public")
                    .load();
            flyway.migrate();
            log.info("Migration completed for tenant [{}]", tenantId);
        } catch (FlywayException e) {
            log.error("Migration FAILED for tenant [{}] - aborting startup", tenantId, e);
            throw new IllegalStateException(
                    "Application startup aborted: migration failed for tenant '" + tenantId + "'", e);
        }
    }

    private HikariDataSource buildHikariDataSource(
            String tenantId,
            TenantDataSourceProperties.TenantDsConfig cfg) {

        TenantDataSourceProperties.PoolConfig pool = cfg.getPool();

        HikariConfig hikari = new HikariConfig();
        hikari.setPoolName("HikariPool-" + tenantId);
        hikari.setJdbcUrl(cfg.getUrl());
        hikari.setUsername(cfg.getUsername());
        hikari.setPassword(cfg.getPassword());

        if (cfg.getDriverClassName() != null) {
            hikari.setDriverClassName(cfg.getDriverClassName());
        }

        hikari.setMaximumPoolSize(pool.getMaximumPoolSize());
        hikari.setMinimumIdle(pool.getMinimumIdle());
        hikari.setConnectionTimeout(pool.getConnectionTimeout());
        hikari.setIdleTimeout(pool.getIdleTimeout());
        hikari.setMaxLifetime(pool.getMaxLifetime());

        // Validate connections on borrow
        hikari.setConnectionTestQuery("SELECT 1");

        return new HikariDataSource(hikari);
    }
}
