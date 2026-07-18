package com.multi.tenancy.config;

import com.multi.tenancy.context.TenantContext;
import org.springframework.jdbc.datasource.lookup.AbstractRoutingDataSource;

import javax.sql.DataSource;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class TenantDataSourceRouter extends AbstractRoutingDataSource {

    private final Map<Object, DataSource> tenantDataSources = new ConcurrentHashMap<>();
    private volatile DataSource defaultDataSource;

    public void register(String tenantId, DataSource dataSource) {
        tenantDataSources.put(tenantId, dataSource);
    }

    public boolean isRegistered(String tenantId) {
        return tenantDataSources.containsKey(tenantId);
    }

    public void setDefaultTenant(String tenantId) {
        DataSource ds = tenantDataSources.get(tenantId);
        if (ds == null) {
            throw new IllegalStateException("Cannot set default tenant — [" + tenantId + "] is not registered");
        }
        this.defaultDataSource = ds;
    }

    @Override
    protected DataSource determineTargetDataSource() {
        Object lookupKey = determineCurrentLookupKey();
        DataSource ds = lookupKey != null ? tenantDataSources.get(lookupKey) : null;

        if (ds == null) {
            ds = defaultDataSource;
        }
        if (ds == null) {
            throw new IllegalStateException(
                    "No DataSource found for tenant [" + lookupKey + "] and no default is set"
            );
        }
        return ds;
    }

    @Override
    protected Object determineCurrentLookupKey() {
        return TenantContext.getTenantId();
    }

    @Override
    public void afterPropertiesSet() {
        // no-op — this router manages its own map instead of the parent's static resolvedDataSources
    }
}