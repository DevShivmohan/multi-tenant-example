CREATE TABLE tenant_configs (
    id                  VARCHAR(36)     PRIMARY KEY,
    tenant_id           VARCHAR(100)    NOT NULL UNIQUE,
    db_url              VARCHAR(500)    NOT NULL,
    db_username         VARCHAR(100)    NOT NULL,
    db_password         VARCHAR(255)    NOT NULL,
    driver_class_name   VARCHAR(255)    NOT NULL DEFAULT 'org.postgresql.Driver',
    maximum_pool_size   INTEGER         NOT NULL DEFAULT 10,
    minimum_idle        INTEGER         NOT NULL DEFAULT 2,
    connection_timeout  BIGINT          NOT NULL DEFAULT 30000,
    idle_timeout        BIGINT          NOT NULL DEFAULT 600000,
    max_lifetime        BIGINT          NOT NULL DEFAULT 1800000,
    active              BOOLEAN         NOT NULL DEFAULT TRUE,
    created_at          TIMESTAMP       NOT NULL DEFAULT now(),
    updated_at          TIMESTAMP       NOT NULL DEFAULT now()
);

CREATE INDEX idx_tenant_configs_active ON tenant_configs (active);