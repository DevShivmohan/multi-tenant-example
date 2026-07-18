package com.multi.tenancy.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "master.datasource")
public class MasterDataSourceProperties {

    private String url;
    private String username;
    private String password;
    private String driverClassName;
    private Pool pool = new Pool();

    @Data
    public static class Pool {
        private int maximumPoolSize = 5;
        private int minimumIdle = 1;
        private long connectionTimeout = 30000;
        private long idleTimeout = 600000;
        private long maxLifetime = 1800000;
    }
}