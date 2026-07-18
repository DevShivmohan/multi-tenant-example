package com.multi.tenancy.filter;

import com.multi.tenancy.context.TenantContext;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.io.IOException;

/**
 * Servlet filter that extracts the tenant ID from the X-Tenant-ID request header
 * and stores it in TenantContext before the request reaches any service layer.
 * <p>
 * The finally block guarantees the context is cleared even when exceptions occur,
 * preventing tenant data leaks across request threads.
 * <p>
 * Order(1) ensures this runs before all other filters.
 */
@Component
@Order(1)
public class TenantFilter implements Filter {

    private static final Logger log = LoggerFactory.getLogger(TenantFilter.class);
    public static final String TENANT_HEADER = "X-Tenant-ID";

    @Override
    public void doFilter(
            ServletRequest request,
            ServletResponse response,
            FilterChain chain) throws IOException, ServletException {
        log.info("Tenant filter invoking.............");
        HttpServletRequest httpRequest = (HttpServletRequest) request;
        HttpServletResponse httpResponse = (HttpServletResponse) response;

        String tenantId = httpRequest.getHeader(TENANT_HEADER);

        try {
            if (!StringUtils.hasText(tenantId)) {
                log.warn("Request to [{}] missing {} header",
                        httpRequest.getRequestURI(), TENANT_HEADER);
                httpResponse.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                httpResponse.setContentType("application/json");
                httpResponse.getWriter().write(
                        "{\"error\":\"Missing required header: " + TENANT_HEADER + "\"}"
                );
                return;
            }

            TenantContext.setTenantId(tenantId.trim().toLowerCase());
            log.debug("Tenant filter set context -> {}", tenantId);

            chain.doFilter(request, response);

        } finally {
            // CRITICAL: always clear to prevent ThreadLocal leaks in thread pools
            TenantContext.clear();
        }
    }
}
