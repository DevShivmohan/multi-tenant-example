package com.multi.tenancy.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import lombok.Data;

@Data
public class TenantRegistrationRequest {

    @NotBlank
    private String tenantId;

    @NotBlank
    private String dbUrl;

    @NotBlank
    private String dbUsername;

    @NotBlank
    private String dbPassword;

    private String driverClassName = "org.postgresql.Driver";

    @Positive
    private Integer maximumPoolSize = 10;

    @Positive
    private Integer minimumIdle = 2;

    private Long connectionTimeout = 30000L;
    private Long idleTimeout = 600000L;
    private Long maxLifetime = 1800000L;
}