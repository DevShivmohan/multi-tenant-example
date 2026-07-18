package com.multi.tenancy.config;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class TenantConfigRepository {

    private final JdbcTemplate masterJdbcTemplate;

    public TenantConfigRepository(JdbcTemplate masterJdbcTemplate) {
        this.masterJdbcTemplate = masterJdbcTemplate;
    }

    private static final RowMapper<TenantConfig> ROW_MAPPER = (rs, rowNum) -> TenantConfig.builder()
            .id(rs.getString("id"))
            .tenantId(rs.getString("tenant_id"))
            .dbUrl(rs.getString("db_url"))
            .dbUsername(rs.getString("db_username"))
            .dbPassword(rs.getString("db_password"))
            .driverClassName(rs.getString("driver_class_name"))
            .maximumPoolSize(rs.getInt("maximum_pool_size"))
            .minimumIdle(rs.getInt("minimum_idle"))
            .connectionTimeout(rs.getLong("connection_timeout"))
            .idleTimeout(rs.getLong("idle_timeout"))
            .maxLifetime(rs.getLong("max_lifetime"))
            .active(rs.getBoolean("active"))
            .createdAt(rs.getTimestamp("created_at").toLocalDateTime())
            .updatedAt(rs.getTimestamp("updated_at").toLocalDateTime())
            .build();

    public List<TenantConfig> findAllActive() {
        return masterJdbcTemplate.query(
                "SELECT * FROM tenant_configs WHERE active = TRUE", ROW_MAPPER
        );
    }

    public Optional<TenantConfig> findByTenantId(String tenantId) {
        List<TenantConfig> results = masterJdbcTemplate.query(
                "SELECT * FROM tenant_configs WHERE tenant_id = ?", ROW_MAPPER, tenantId
        );
        return results.stream().findFirst();
    }

    public boolean existsByTenantId(String tenantId) {
        Integer count = masterJdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM tenant_configs WHERE tenant_id = ?", Integer.class, tenantId
        );
        return count != null && count > 0;
    }

    public TenantConfig save(TenantConfig config) {
        String id = UUID.randomUUID().toString();

        masterJdbcTemplate.update(
                "INSERT INTO tenant_configs " +
                        "(id, tenant_id, db_url, db_username, db_password, driver_class_name, " +
                        " maximum_pool_size, minimum_idle, connection_timeout, idle_timeout, max_lifetime, active) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, TRUE)",
                id,
                config.getTenantId(),
                config.getDbUrl(),
                config.getDbUsername(),
                config.getDbPassword(),
                config.getDriverClassName(),
                config.getMaximumPoolSize(),
                config.getMinimumIdle(),
                config.getConnectionTimeout(),
                config.getIdleTimeout(),
                config.getMaxLifetime()
        );

        return findByTenantId(config.getTenantId()).orElseThrow(() ->
                new IllegalStateException("Failed to reload saved tenant config for id " + id)
        );
    }
}