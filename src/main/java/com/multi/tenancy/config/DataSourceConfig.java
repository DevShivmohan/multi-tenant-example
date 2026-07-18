package com.multi.tenancy.config;

import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import javax.sql.DataSource;

@Configuration
@EnableAutoConfiguration(exclude = {DataSourceAutoConfiguration.class})
public class DataSourceConfig {

    @Primary
    @Bean(name = "dataSource")
    public DataSource dataSource(DataSource masterDataSource) {
        TenantDataSourceRouter router = new TenantDataSourceRouter();

        // master_db itself is reachable as tenant key "master" — useful for admin/tenant-management
        // queries only; product/order entities are NOT expected to exist in master_db's schema.
        router.register("master", masterDataSource);
        router.setDefaultTenant("master");

        return router;
    }

    /**
     * Runs after the router bean exists but before the app finishes starting.
     * Loads every tenant row from master_db, builds its pool, migrates it,
     * and registers it — all before the context finishes refreshing.
     */
    @Bean
    public ApplicationRunnerTenantLoader tenantLoader(TenantConfigService tenantConfigService) {
        return new ApplicationRunnerTenantLoader(tenantConfigService);
    }

    /**
     * Small dedicated runner so tenant loading happens deterministically at startup.
     */
    public static class ApplicationRunnerTenantLoader
            implements org.springframework.boot.ApplicationRunner {

        private final TenantConfigService tenantConfigService;

        public ApplicationRunnerTenantLoader(TenantConfigService tenantConfigService) {
            this.tenantConfigService = tenantConfigService;
        }

        @Override
        public void run(org.springframework.boot.ApplicationArguments args) {
            tenantConfigService.loadAndRegisterAllTenants();
        }
    }
}