package com.multi.tenancy.config;

import com.multi.tenancy.context.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.datasource.lookup.AbstractRoutingDataSource;

/**
 * Routes database connections to the correct tenant datasource
 * based on the TenantContext ThreadLocal value.
 *
 * Spring calls determineCurrentLookupKey() before every getConnection(),
 * which makes routing transparent to the rest of the application.
 */
public class TenantDataSourceRouter extends AbstractRoutingDataSource {

    private static final Logger log = LoggerFactory.getLogger(TenantDataSourceRouter.class);

    @Override
    protected Object determineCurrentLookupKey() {
        String tenantId = TenantContext.getTenantId();
        log.debug("Routing datasource lookup to tenant: {}", tenantId);
        return tenantId==null ? "master_db" : tenantId;
    }
}
