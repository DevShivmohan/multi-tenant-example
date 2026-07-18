package com.multi.tenancy.config;

import com.multi.tenancy.config.TenantDataSourceRouter;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.util.List;

@Service
public class TenantConfigService {

    private static final Logger log = LoggerFactory.getLogger(TenantConfigService.class);

    private final TenantConfigRepository repository;
    private final TenantDataSourceRouter router;

    public TenantConfigService(TenantConfigRepository repository, TenantDataSourceRouter router) {
        this.repository = repository;
        this.router = router;
    }

    /** Called once at startup — loads every active tenant from master_db and registers it. */
    public void loadAndRegisterAllTenants() {
        List<TenantConfig> configs = repository.findAllActive();
        if (configs.isEmpty()) {
            log.warn("No active tenants found in tenant_configs table.");
        }
        for (TenantConfig config : configs) {
            buildMigrateAndRegister(config);
        }
    }

    /** Called by the admin API to onboard a new tenant at runtime, no restart needed. */
    public TenantConfig registerNewTenant(TenantConfig incoming) {
        if (repository.existsByTenantId(incoming.getTenantId())) {
            throw new IllegalArgumentException("Tenant already exists: " + incoming.getTenantId());
        }

        TenantConfig saved = repository.save(incoming);
        buildMigrateAndRegister(saved);
        return saved;
    }

    private void buildMigrateAndRegister(TenantConfig config) {
        String tenantId = config.getTenantId();
        log.info("Provisioning datasource for tenant [{}]", tenantId);

        HikariDataSource ds = buildHikariDataSource(config);

        migrateTenant(tenantId, ds);

        router.register(tenantId, ds);
        log.info("Tenant [{}] registered and ready -> {}", tenantId, config.getDbUrl());
    }

    private HikariDataSource buildHikariDataSource(TenantConfig config) {
        HikariConfig hikari = new HikariConfig();
        hikari.setPoolName("HikariPool-" + config.getTenantId());
        hikari.setJdbcUrl(config.getDbUrl());
        hikari.setUsername(config.getDbUsername());
        hikari.setPassword(config.getDbPassword());
        hikari.setDriverClassName(
                config.getDriverClassName() != null ? config.getDriverClassName() : "org.postgresql.Driver"
        );
        hikari.setMaximumPoolSize(config.getMaximumPoolSize());
        hikari.setMinimumIdle(config.getMinimumIdle());
        hikari.setConnectionTimeout(config.getConnectionTimeout());
        hikari.setIdleTimeout(config.getIdleTimeout());
        hikari.setMaxLifetime(config.getMaxLifetime());

        return new HikariDataSource(hikari);
    }

    private void migrateTenant(String tenantId, DataSource ds) {
        try {
            Flyway flyway = Flyway.configure()
                    .dataSource(ds)
                    .locations("classpath:db/migration/tenant")
                    .baselineOnMigrate(true)
                    .load();

            flyway.migrate();
            log.info("Migration completed for tenant [{}]", tenantId);
        } catch (FlywayException e) {
            log.error("Migration FAILED for tenant [{}]", tenantId, e);
            throw new IllegalStateException(
                    "Failed to migrate schema for tenant '" + tenantId + "'", e);
        }
    }
}