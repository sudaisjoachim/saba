# Saba API

Saba is a restaurant table-side ordering backend for Android table kiosks and Web QR ordering clients. It provides a versioned REST API for restaurant menus, table sessions, order rounds and billing, with PostgreSQL as the source of truth for menu availability, order state and pricing. The current implemented routes and the agreed customer, employee, management, and integration contract are tracked in [docs/frontend-api-contract.md](docs/frontend-api-contract.md) and [docs/api.md](docs/api.md).

The backend is designed as a layered modular monolith using Spring Boot and Java 21. Business rules belong in application services; database changes are managed with Flyway migrations. The design keeps order submission idempotent and prices reproducible, and persists kitchen/POS delivery requests in a transactional outbox.

## Technology

- Java 21 and Spring Boot
- Gradle Wrapper
- PostgreSQL, Spring Data JPA and Flyway
- Spring Boot Actuator for health checks
- Docker Compose for local development
- GitHub Actions for build and test

## Run locally on Windows

Requirements: IntelliJ IDEA, JDK 21, and Docker Desktop.

1. Copy `.env.template` to `.env` in the project root:

   ```powershell
   Copy-Item .env.template .env
   ```

   Edit `.env` and set `POSTGRES_USER` and `POSTGRES_PASSWORD` for your local database. Keep `.env` untracked; never use local credentials outside your machine.
2. Start the API and PostgreSQL from PowerShell. Flyway runs the migrations when the API starts:

   ```powershell
   docker compose up --build
   ```

3. Check the API health at `http://localhost:8080/actuator/health`.
4. Stop the services with `Ctrl+C`, then run `docker compose down`. Add `-v` only when you intend to delete the local database volume.

To run the application from IntelliJ instead, start only PostgreSQL with `docker compose up db`, then run `SabaApiApplication` with active profile `local`. Set `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `FLYWAY_USERNAME`, and `FLYWAY_PASSWORD` in the IntelliJ run configuration, using the local `.env` values. The DB and Flyway users can match locally.

The application tests connect to PostgreSQL and assert that Flyway created the expected tables, so start the local database before running tests:

```powershell
docker compose up -d db
$localDb = Get-Content .env | ConvertFrom-StringData
$env:DB_URL = "jdbc:postgresql://localhost:5432/$($localDb.POSTGRES_DB)"
$env:DB_USERNAME = $localDb.POSTGRES_USER
$env:DB_PASSWORD = $localDb.POSTGRES_PASSWORD
$env:FLYWAY_USERNAME = $env:DB_USERNAME
$env:FLYWAY_PASSWORD = $env:DB_PASSWORD
.\gradlew.bat test
```

The project uses the Java 21 toolchain specified by the technical design. Select a JDK 21 installation for the Gradle JVM in IntelliJ.

## Deployment profiles

Use `SPRING_PROFILES_ACTIVE=uat` or `SPRING_PROFILES_ACTIVE=prod` outside local development. Both profiles require `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD`; optionally supply `FLYWAY_USERNAME` and `FLYWAY_PASSWORD` for a separate migration role. They contain no committed credentials or local database defaults. Flyway runs at startup by default. If a deployment pipeline runs migrations separately, set `FLYWAY_ENABLED=false` for the application process.

## Initial schema

The Flyway migrations create restaurants and dining tables, the menu catalog, table sessions and order lines, payments, audit history, per-branch payment provider configuration, fiscal submissions, order idempotency, receipts, and the kitchen/POS transactional outbox. Never edit a migration after it has been applied to a shared database.

## Architecture and roadmap

The initial scope covers restaurant/table sessions, menu delivery, order submission and pricing. A submitted order is not considered delivered to the kitchen until a downstream adapter acknowledges it; the outbox is the reliable integration boundary.

Implemented APIs include public menu/hours reads, table-session opening, order submission/history and management, restaurant receipt settings and hours, partial/full payment recording, immutable issued-receipt snapshots, and Kitchen/POS outbox dispatch/acknowledgement/retry. The frontend API contract records the remaining release work: provisioned table QR credentials and protected session lifecycle, employee/manager identity and restaurant-scoped roles, employee queue and management CRUD APIs, provider-verified guest payments, and production integration credentials. API implementation does not imply that these routes are currently authorized for production; do not expose protected routes until the contract's release checklist is satisfied. Menu translations, fiscal-provider submission, and receipt file delivery remain deferred.

The Java packages follow the layered modular-monolith layout: `config`, `controller`, `domain`, `dto`, `repository`, `service` (menu/order/session/pricing), `security`, `integration` (kitchen/POS/payment/fiscal), `mapper`, and `exception`. Package documentation marks the intended boundaries; feature classes are added with their implementations rather than as empty placeholders. Payment and Rwanda fiscal adapters are not implemented yet; use certified provider contracts and keep credentials in environment-specific secret storage.