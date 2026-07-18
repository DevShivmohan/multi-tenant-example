package com.multi.tenancy.controller;
import com.multi.tenancy.config.TenantConfig;
import com.multi.tenancy.config.TenantConfigRepository;
import com.multi.tenancy.config.TenantConfigService;
import com.multi.tenancy.dto.TenantRegistrationRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/tenants")
public class TenantAdminController {

    private final TenantConfigService tenantConfigService;
    private final TenantConfigRepository tenantConfigRepository;

    public TenantAdminController(TenantConfigService tenantConfigService,
                                 TenantConfigRepository tenantConfigRepository) {
        this.tenantConfigService = tenantConfigService;
        this.tenantConfigRepository = tenantConfigRepository;
    }

    @PostMapping
    public ResponseEntity<TenantConfig> registerTenant(@Valid @RequestBody TenantRegistrationRequest req) {
        TenantConfig incoming = TenantConfig.builder()
                .tenantId(req.getTenantId())
                .dbUrl(req.getDbUrl())
                .dbUsername(req.getDbUsername())
                .dbPassword(req.getDbPassword())
                .driverClassName(req.getDriverClassName())
                .maximumPoolSize(req.getMaximumPoolSize())
                .minimumIdle(req.getMinimumIdle())
                .connectionTimeout(req.getConnectionTimeout())
                .idleTimeout(req.getIdleTimeout())
                .maxLifetime(req.getMaxLifetime())
                .build();

        TenantConfig saved = tenantConfigService.registerNewTenant(incoming);
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    @GetMapping
    public ResponseEntity<?> listTenants() {
        return ResponseEntity.ok(tenantConfigRepository.findAllActive());
    }
}