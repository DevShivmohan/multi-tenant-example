package com.multi.tenancy.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

@Component
@ConfigurationProperties(prefix = "tenants")
@Data
public class TenantDataSourceProperties {
    private String defaultTenant;
    private Map<String, TenantDsConfig> datasources = new HashMap<>();

    @Data
    public static class TenantDsConfig {
        private String url;
        private String username;
        private String password;
        private String driverClassName;
        private PoolConfig pool = new PoolConfig();
    }

    @Data
    public static class PoolConfig {
        private int maximumPoolSize = 10;
        private int minimumIdle = 2;
        private long connectionTimeout = 30000;
        private long idleTimeout = 600000;
        private long maxLifetime = 1800000;
    }
}
