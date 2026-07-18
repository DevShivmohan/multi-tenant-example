package com.multi.tenancy.config;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class TenantConfig {
    private String id;
    private String tenantId;
    private String dbUrl;
    private String dbUsername;
    private String dbPassword;
    private String driverClassName;
    private Integer maximumPoolSize;
    private Integer minimumIdle;
    private Long connectionTimeout;
    private Long idleTimeout;
    private Long maxLifetime;
    private Boolean active;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}