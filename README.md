# Gavrilova Studio — online shop

Online shop for a fashion designer (Latvia): catalogue (Men / Women / Home → subcategories),
product variants (size, colour), cart, orders and online payment.

> Working name of the repository: `atelier-shop`. Brand / domain: Gavrilova (most likely `gavrilova.studio`).

## Stack

- **Backend:** Java 21, Spring Boot 4, Spring Security (JWT), Spring Data JPA, PostgreSQL, Liquibase, MapStruct
- **Storage:** S3-compatible (local server to be chosen in step 2.8)
- **Payments:** Stripe Checkout
- **Frontend:** to be decided (React + TypeScript or Vue 3 + TypeScript)

## Structure

```
backend/    Spring Boot application
frontend/   web client
PLAN.md     project plan and decisions
TZ.md       step-by-step specification
```

## Running locally

### Requirements

- JDK 21 (e.g. Temurin)
- Docker with Docker Compose

### 1. Configure

```bash
cp .env.sample .env
```

Fill in `.env`. For local development:

| Key | Value |
|-----|-------|
| `DB_HOST` / `DB_PORT` | `localhost` / `5433` |
| `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD` | any values; the Postgres container is created with them |
| `JWT_SECRET` | at least 32 characters: `openssl rand -base64 48` |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | first admin account, created on startup if missing |

### 2a. Everything in Docker

```bash
docker compose up --build
```

The app waits for a healthy Postgres, applies Liquibase migrations and starts on
`http://localhost:8080` (change the host port with `APP_PORT` in `.env`).

### 2b. Database in Docker, app from the IDE

```bash
docker compose up -d postgres
cd backend
./mvnw spring-boot:run      # or run ShopApplication in IntelliJ IDEA
```

`.env` is picked up automatically, from both the repository root and `backend/`.

### 3. Check

- Health: <http://localhost:8080/actuator/health>
- Swagger UI: <http://localhost:8080/swagger-ui.html>.
  Log in with `POST /auth/login`, press **Authorize** and paste the token (without `Bearer `).

## Tests and code style

```bash
cd backend
./mvnw verify
```

Runs Checkstyle and all tests. Integration tests start PostgreSQL via Testcontainers,
so Docker must be running. CI (GitHub Actions) runs the same command.

## Smoke check

After a TZ step the running app is checked by a scenario in `scripts/smoke/steps/<step>.ps1`
(happy path plus 401, 403, 400, 404, 409 and paging bounds). From the repository root:

```powershell
.\scripts\smoke\run.ps1 -Step 2.3     # one step
.\scripts\smoke\run.ps1 -Step all     # every step, as a regression check
```

If PowerShell refuses to run scripts:
`powershell -ExecutionPolicy Bypass -File .\scripts\smoke\run.ps1 -Step 2.3`.

- The app starts from `TestShopApplication` (`mvnw spring-boot:test-run`) on port 18080, with
  its own Postgres from Testcontainers: an empty database on every run, the dev database is
  not touched. Docker must be running.
- The admin is created from a random password generated for the run and kept nowhere;
  `ADMIN_*` from `.env` is not used. A regular user is registered by the script.
  None of this is in the jar: it all lives in `src/test` and `scripts/`.
- Prints a table `# | ref | request | what and why | expected | got | ✅/❌` and the bodies
  of failed rows and error responses; the report and the app log are in `backend/target/smoke/`.
  Exit code 1 if any row failed. The script stops only the process tree it started.
