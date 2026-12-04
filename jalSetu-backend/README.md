# JalSetu AI — Backend (Spring Boot 3.x + PostgreSQL / PostGIS)

AI-assisted Lake Pollution Monitoring and Response Platform for Bhopal, Madhya Pradesh.

## Technology Stack
- **Java 21+** / **Spring Boot 3.4.5** / **Maven Wrapper** (`mvnw` / `mvnw.cmd`)
- **Spring Web**, **Spring Data JPA**, **Hibernate Spatial**, **Spring Security + JWT (jjwt)**
- **PostgreSQL 16 + PostGIS 3.4** with **Flyway** migrations
- **OpenAPI / Swagger UI** (`springdoc-openapi`)
- **JUnit 5 + Mockito + Spring Security Test**

## Quick Start (Docker Compose)
From the repository root (`d:\Jalsetu`):
```bash
cp .env.example .env
docker compose up --build
```
- Backend API: `http://localhost:8080`
- Swagger UI: `http://localhost:8080/swagger-ui.html`
- OpenAPI Spec: `http://localhost:8080/v3/api-docs`

## Running Locally Without Docker
Ensure PostgreSQL with PostGIS extension is running, then:
```bash
cd backend
./mvnw spring-boot:run
```

## Running Tests
Tests use the `test` profile (H2 in PostgreSQL mode) so they run reliably without requiring a live Postgres container:
```bash
cd backend
./mvnw test
```

## Account provisioning and password recovery
Public registration creates Citizen accounts only. Administrator and Field Officer accounts must be provisioned through the authorized administrative process. Password reset email delivery is not configured in this deployment; the recovery screen reports this instead of claiming that an email was sent. Configure and integrate a trusted mail provider before enabling self-service recovery in production.

For initial setup only, `BootstrapAdminProvisioner` can create an ADMIN when `APP_BOOTSTRAP_ADMIN_ENABLED=true` and `BOOTSTRAP_ADMIN_NAME`, `BOOTSTRAP_ADMIN_EMAIL`, and `BOOTSTRAP_ADMIN_PASSWORD` are supplied through the environment. It has no fallback credentials and skips creation if an active ADMIN already exists. After the first administrator is provisioned, disable the flag and clear the bootstrap credentials from the environment. Do not commit real `.env` files.

The historical V2/V3 seed migrations no longer create demo users or set demo passwords. Because these migration files may already be recorded in local Flyway history, their checksums change. For an existing development database:

1. Stop the backend process; leave PostgreSQL and its volume intact.
2. Take and verify a database backup.
3. Run `flyway repair` once using the same JDBC URL, user, and password as the backend. This updates recorded checksums only; it does not run migrations or change application rows.
4. If the database has no other active ADMIN after old seed accounts are retired, supply a new administrator through the one-time bootstrap environment variables and set the enable flag for that startup. Start the backend normally with Flyway enabled. V7 disables and anonymizes old seeded identities in place so report, inspection, and audit foreign keys and records remain intact.

Do not run `flyway clean`, delete database volumes, or edit `flyway_schema_history` manually. The V2/V3 edits are intentional; a checksum mismatch before the one-time repair is expected and should not be bypassed by disabling validation.

## API Modules
- `/api/auth` — Register, Login, Logout (token invalidation), Forgot/Reset Password, Current User
- `/api/users` — Profile management, Admin user & role management, Field officer listing
- `/api/reports` — Citizen pollution reporting (with multipart image upload), status workflow, history
- `/api/gis` — GeoJSON FeatureCollection endpoints for waterbodies, reports, sampling points, hotspots, inspections
- `/api/water-quality` — Sampling readings, parameter measurements, trends, simulated vs. verified tracking
- `/api/hotspots` — Explainable AI-assisted weighted priority scoring (0–100)
- `/api/inspections` & `/api/actions` — Field officer inspections and corrective action workflows
- `/api/notifications` — Read/unread notification management
- `/api/dashboard` — Real-time KPIs and analytics calculated from database records
