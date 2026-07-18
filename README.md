# multi-tenant-example

A Spring Boot proof-of-concept demonstrating **database-per-tenant multi-tenancy** with PostgreSQL, dynamic tenant registration, Flyway-managed schema migrations, and correct `@Transactional` handling across a routing `DataSource`.

Instead of hardcoding tenant database connections in `application.yml`, this project keeps a `master_db` database that acts as a **tenant registry** — tenant connection details live in a table, and new tenants can be onboarded live via a REST API without restarting the application.

---

## Table of Contents

- [Architecture](#architecture)
- [Tech Stack](#tech-stack)
- [Project Structure](#project-structure)
- [How It Works](#how-it-works)
- [Prerequisites](#prerequisites)
- [Setup](#setup)
- [Configuration](#configuration)
- [Running the Application](#running-the-application)
- [API Reference](#api-reference)
- [Migrations](#migrations)
- [Transaction Handling](#transaction-handling)
- [Troubleshooting](#troubleshooting)
- [Roadmap / Known Limitations](#roadmap--known-limitations)

---

## Architecture

```
                        ┌─────────────────────┐
                        │      master_db       │
                        │  tenant_configs table │
                        └──────────┬───────────┘
                                   │ read at startup /
                                   │ on new tenant registration
                                   ▼
                     ┌─────────────────────────────┐
                     │   TenantDataSourceRouter      │
                     │ (AbstractRoutingDataSource)    │
                     └──────────┬──────────────────┘
                                │ resolves per-request via
                                │ TenantContext (ThreadLocal)
              ┌─────────────────┼─────────────────┐
              ▼                 ▼                 ▼
       ┌────────────┐   ┌────────────┐    ┌────────────┐
       │ tenant1_db  │   │ tenant2_db  │    │ tenant3_db  │
       │ (Hikari)    │   │ (Hikari)    │    │ (Hikari)    │
       └────────────┘   └────────────┘    └────────────┘
```

**Request flow:**

1. Every incoming request carries an `X-Tenant-ID` header.
2. `TenantFilter` (a `OncePerRequestFilter` at `Ordered.HIGHEST_PRECEDENCE`) resolves the header, validates the tenant is registered, and sets it on a `ThreadLocal` via `TenantContext` — **before** Spring's transaction AOP or MVC dispatch runs.
3. When a `@Transactional` service method begins, `JpaTransactionManager` asks the `TenantDataSourceRouter` for a connection. The router reads `TenantContext.getCurrentTenant()` and hands back the correct tenant's Hikari-pooled connection.
4. All reads/writes in that transaction happen against exactly one tenant's database. Commit/rollback is atomic per tenant.
5. `TenantContext` is cleared in a `finally` block once the request completes, so thread-pool reuse never leaks a tenant into the next request.

---

## Tech Stack

| Layer | Technology |
|---|---|
| Language | Java 17+ |
| Framework | Spring Boot 3.x (Spring MVC, Spring Data JPA, Spring Transaction) |
| Database | PostgreSQL |
| Connection Pooling | HikariCP |
| Schema Migrations | Flyway |
| Build Tool | Gradle |
| ORM | Hibernate (via Spring Data JPA) |
| Boilerplate reduction | Lombok |

---

## Project Structure

```
src/main/java/com/multi/tenancy/
├── config/
│   ├── DataSourceConfig.java          # Builds/wires the routing DataSource; excludes Boot's auto-config
│   ├── MasterDataSourceConfig.java    # Bootstrap connection to master_db + migrates its own schema
│   ├── MasterDataSourceProperties.java
│   ├── JpaConfig.java                 # EntityManagerFactory + JpaTransactionManager wired to the router
│   ├── TenantDataSourceRouter.java    # AbstractRoutingDataSource, mutable at runtime
│   ├── TenantContext.java             # ThreadLocal holding the current request's tenant id
│   └── TenantFilter.java              # Resolves X-Tenant-ID header before any transaction opens
├── tenant/
│   ├── TenantConfig.java              # Plain POJO mapped from tenant_configs (JDBC, not JPA)
│   ├── TenantConfigRepository.java    # JdbcTemplate-based CRUD against master_db
│   ├── TenantConfigService.java       # Builds Hikari pool + runs Flyway migration + registers tenant
│   ├── TenantRegistrationRequest.java # Validated request DTO for onboarding a tenant
│   └── TenantAdminController.java     # REST endpoints to register/list tenants
├── entity/
│   ├── Product.java
│   └── Order.java
├── service/
│   └── OrderService.java              # Example @Transactional flow (stock decrement + order create)
├── repository/
│   ├── ProductRepository.java
│   └── OrderRepository.java
└── web/
    └── GlobalExceptionHandler.java

src/main/resources/
├── application.yml
└── db/migration/
    ├── master/                        # Runs only against master_db
    │   └── V1__create_tenant_configs_table.sql
    └── tenant/                        # Runs against every tenant database
        └── V1__create_products_and_orders_tables.sql
```

---

## How It Works

### 1. Master database bootstraps first

`master.datasource.*` in `application.yml` is a **static** connection — it has to be, since you can't look up tenant configs in a database you haven't connected to yet. `MasterDataSourceConfig` builds this Hikari pool and immediately runs Flyway against `db/migration/master`, creating the `tenant_configs` table.

### 2. Tenants are rows, not YAML

```sql
tenant_configs (
    id, tenant_id, db_url, db_username, db_password, driver_class_name,
    maximum_pool_size, minimum_idle, connection_timeout, idle_timeout,
    max_lifetime, active, created_at, updated_at
)
```

`id` is a randomly generated UUID string, created in Java (`UUID.randomUUID().toString()`) rather than a DB-native UUID type, and stored as `VARCHAR(36)`.

### 3. Startup loads every active tenant

On boot, `TenantConfigService.loadAndRegisterAllTenants()` reads all `active = true` rows and, for each one:
- builds a dedicated `HikariDataSource`,
- runs Flyway migrations from `db/migration/tenant` against it,
- registers it into the live `TenantDataSourceRouter`.

Only after every tenant is migrated does the router become fully populated — satisfying the requirement that **all tenant schemas are up to date before the app starts serving traffic**.

### 4. New tenants can be added without a restart

`POST /api/admin/tenants` inserts a new row into `tenant_configs`, then performs the same build → migrate → register sequence live, adding the new tenant to the router immediately.

### 5. `master` is a fallback tenant, not a data tenant

`master` is registered in the router as the default target (for cases where `TenantContext` resolves to `null`), but it only has a `tenant_configs` table — it is **not** expected to hold `products`/`orders`. Admin endpoints are the only routes that should ever resolve to `master`; all business endpoints require a valid `X-Tenant-ID` header.

---

## Prerequisites

- JDK 17+
- PostgreSQL 13+ running locally (or reachable)
- Gradle (or use the included `./gradlew` wrapper — no local Gradle install needed)

Create the databases you plan to use, e.g.:

```sql
CREATE DATABASE master_db;
CREATE DATABASE tenant1_db;
CREATE DATABASE tenant2_db;
CREATE DATABASE tenant3_db;
```

---

## Setup

```bash
git clone https://github.com/DevShivmohan/multi-tenant-example.git
cd multi-tenant-example
git checkout multitenant-with-register
```

---

## Configuration

`src/main/resources/application.yml`:

```yaml
server:
  port: 8081

spring:
  application:
    name: multi-tenant-PoC
  jpa:
    open-in-view: false
    hibernate:
      ddl-auto: validate      # Flyway owns schema, not Hibernate
    show-sql: true
    properties:
      hibernate:
        format_sql: true
        dialect: org.hibernate.dialect.PostgreSQLDialect
        connection:
          handling_mode: DELAYED_ACQUISITION_AND_RELEASE_AFTER_TRANSACTION

master:
  datasource:
    url: jdbc:postgresql://localhost:5432/master_db
    driver-class-name: org.postgresql.Driver
    username: postgres
    password: root
    pool:
      maximum-pool-size: 5
      minimum-idle: 1
      connection-timeout: 30000
      idle-timeout: 600000
      max-lifetime: 1800000

tenants:
  default-tenant: master
```

> **Do not** commit real credentials. For anything beyond local dev, externalize `master.datasource.password` via an environment variable (`${MASTER_DB_PASSWORD}`) or a secrets manager, and do the same for any tenant passwords seeded via migration.

---

## Running the Application

```bash
./gradlew bootRun
```

On first boot:
1. Flyway migrates `master_db` (creates `tenant_configs`).
2. The app reads `tenant_configs` — if empty, it starts with only `master` registered and logs a warning.
3. Register tenants via the admin API (see below), or pre-seed them with a `V2__seed_initial_tenants.sql` migration under `db/migration/master`.

---

## API Reference

### Register a new tenant

```
POST /api/admin/tenants
Content-Type: application/json
```

```json
{
  "tenantId": "tenant1",
  "dbUrl": "jdbc:postgresql://localhost:5432/tenant1_db",
  "dbUsername": "postgres",
  "dbPassword": "root",
  "maximumPoolSize": 10,
  "minimumIdle": 2
}
```

This inserts the row into `tenant_configs`, builds the tenant's connection pool, runs its Flyway migrations, and registers it into the router — all synchronously in one request.

### List active tenants

```
GET /api/admin/tenants
```

### Create a product (tenant-scoped)

```
POST /api/products
Content-Type: application/json
X-Tenant-ID: tenant1
```

```json
{
  "name": "Wireless Mouse",
  "description": "Ergonomic wireless mouse with USB-C receiver",
  "price": 799.00,
  "stock": 150
}
```

### Place an order (tenant-scoped, transactional)

```
POST /api/orders
Content-Type: application/json
X-Tenant-ID: tenant1
```

```json
{
  "productId": 1,
  "quantity": 2,
  "customerEmail": "buyer@example.com"
}
```

Stock decrement and order creation happen in a single `@Transactional` boundary — if either step fails, both roll back together, scoped to `tenant1_db` only.

> Every business endpoint (products, orders) requires the `X-Tenant-ID` header. Requests missing it receive `400 Bad Request`; an unrecognized tenant returns `404 Not Found`. Admin endpoints under `/api/admin/**` are exempt from this check.

---

## Migrations

Two independent Flyway migration paths keep master and tenant schemas from mixing:

| Path | Applies to | Purpose |
|---|---|---|
| `db/migration/master` | `master_db` only | Creates/evolves the `tenant_configs` registry table |
| `db/migration/tenant` | every tenant database | Creates/evolves `products`, `orders`, etc. |

Adding a new tenant-facing table or column means adding a new versioned file under `db/migration/tenant/` (e.g. `V2__add_column.sql`) — it will be applied automatically to every tenant the next time that tenant's pool is (re)built, and to newly registered tenants immediately.

---

## Transaction Handling

- `hibernate.ddl-auto` is set to `validate`, not `update` — Flyway is the single source of schema truth.
- `open-in-view` is disabled; connections are acquired at transaction start and released at transaction end (`DELAYED_ACQUISITION_AND_RELEASE_AFTER_TRANSACTION`), which keeps tenant resolution deterministic.
- `TenantFilter` runs before any `@Transactional` proxy, guaranteeing the router can resolve the correct tenant when `JpaTransactionManager.doBegin()` fires.
- Isolation level should be declared **once**, on the outermost `@Transactional` method of a business operation — declaring conflicting isolation levels on inner, `PROPAGATION_REQUIRED` methods that join the same transaction will throw:
  ```
  Participating transaction with definition [...] specifies isolation level
  which is incompatible with existing transaction
  ```
- Cross-tenant transactions are **not supported** by design — a single `@Transactional` method can only operate against one tenant's database. Cross-tenant aggregation must be done as separate, sequential transactions per tenant.
- `TenantContext` is a plain `ThreadLocal`; it is **not** propagated automatically to `@Async` methods or manually spawned threads. Async work must explicitly carry the tenant id across the thread boundary.

---

## Troubleshooting

| Symptom | Likely cause |
|---|---|
| `relation "tenant_configs" does not exist` | Master Flyway migration hasn't run — check `master.datasource.*` connectivity and `db/migration/master` is on the classpath |
| `No active tenants found in tenant_configs table` (warning, app still starts) | Expected on first boot with no seeded/registered tenants — use the admin API or a seed migration |
| `400 Missing required header: X-Tenant-ID` | Business endpoints require the header; admin endpoints (`/api/admin/**`) do not |
| `404 Unknown tenant` | Tenant isn't registered/active in `tenant_configs`, or `TenantDataSourceRouter` hasn't picked it up yet |
| Isolation level mismatch exception | An inner `@Transactional` method declares a different `isolation` than the outer transaction it's joining — declare isolation once, at the top-level method |
| Migration checksum mismatch on restart | An already-applied Flyway migration file was edited after being run — add a new versioned migration instead of modifying an applied one |

---

## Roadmap / Known Limitations

- Tenant passwords are stored in plaintext in `tenant_configs` — acceptable for a PoC, not for production. Swap for a secrets manager or field-level encryption before going further.
- No authentication/authorization is implemented yet on `/api/admin/**` — anyone who can reach the app can register a tenant. Lock this down before exposing the API externally.
- No tenant deactivation/cleanup flow (`active = false` rows are excluded from `loadAndRegisterAllTenants()`, but there's no endpoint to flip that flag or gracefully drain/close an existing pool yet).
- `TenantContext` propagation for `@Async`/scheduled work is not yet implemented.
