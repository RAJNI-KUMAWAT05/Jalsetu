# JalSetu AI — Development & Audit Progress

## Completed
- [x] **Phase 1–10 (Backend)**: Spring Boot 3.4.5 modular monolith in `backend/` with 13 core entities + token tables, Flyway PostgreSQL/PostGIS migrations (`V1__init_schema.sql`, `V2__seed_reference_data.sql`), JWT + BCrypt security, citizen reporting + image uploads, GIS GeoJSON endpoints, water quality readings/trends, explainable AI hotspot scoring (0–100), inspections + evidence uploads, corrective actions, notifications, and database-backed dashboard analytics.
- [x] **Phase 11 (Frontend Integration)**: Centralized Axios client (`frontend/src/api/*`) wired to `PublicPages.tsx`, `AppShell.tsx`, and `Dashboard.tsx` (login, registration, forgot-password, report submission, map layers, water quality, hotspots, profile, notifications, analytics) while preserving the existing UI.
- [x] **Audit & Hardening**:
  - Closed privilege escalation on `/api/auth/register` (restricted public self-registration to `CITIZEN` only).
  - Closed IDOR in `ReportService.getReportHistory` (citizens can only view history for their own reports).
  - Added inspection evidence upload/retrieval endpoints (`POST/GET /api/inspections/{id}/evidence`) with officer assignment ownership check.
  - Restricted `ActionStatus.APPROVED` to `ADMIN` only.
  - Auto-transitioned verified reports to `INSPECTION_ASSIGNED` when an inspection is created.
  - Added geographical bounding-box/parameter filtering (`GET /api/gis/reports`) and radius search (`GET /api/gis/nearby`).
  - Added water quality verification (`PATCH /api/water-quality/{id}/verify`), deletion (`DELETE /api/water-quality/{id}`), and parameter-wise trend filtering.

## Audit & Hardening (Final Pass)
- [x] **401 vs 403 Handling**: Configured `AuthenticationEntryPoint` (`401 Unauthorized`) and `AccessDeniedHandler` (`403 Forbidden`) in `SecurityConfig.java`.
- [x] **Magic-Byte Upload Validation**: Verified JPEG (`FF D8 FF`), PNG (`89 50 4E 47`), and WebP (`RIFF....WEBP`) headers in `FileStorageService.java`.
- [x] **Scheduled Token Cleanup**: Added `@EnableScheduling` and `TokenCleanupScheduler` to purge expired JWTs and expired/used password reset tokens.
- [x] **Startup Hotspot Initialization**: Added idempotent `HotspotInitializer` (`ApplicationRunner`) so hotspots are computed on fresh startup without duplicates.
- [x] **7-Day Trends & Optimized Dashboard**: Added grouped status/category queries, `weeklyTrends` in `GET /api/dashboard`, `GET /api/dashboard/trends`, and wired `Dashboard.tsx` charts to live data without altering UI appearance.
- [x] **DB-Level GIS Filtering & Sort Allowlist**: Added `PollutionReportRepository.findForGis(...)` bounding-box/attribute filtering, `ReportController` sort allowlist, and `400 Bad Request` handlers in `GlobalExceptionHandler`.

## Verification Status
- **Backend Tests (`mvnw test`)**: Passing (5/5 JUnit 5 tests with `test` profile / H2 PostgreSQL mode).
- **Frontend Build (`npm run build`)**: Passing (`tsc -b && vite build`).
- **Docker Compose (`docker compose config`)**: Validated syntax (`exit 0`). Live Docker/PostGIS container startup could not be tested locally because the Docker Desktop daemon is not running on the host.
