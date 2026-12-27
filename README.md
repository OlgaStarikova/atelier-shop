# Atelier Shop

Online shop for a fashion designer in Latvia: a multilingual catalogue (category tree, products,
size and colour variants), clothes made to order and sewn to the customer's measurements, cart,
orders and online payment.

Requirements were gathered through interviews with the client; see the
[decisions log](docs/requirements-log.md). The detailed spec (TZ.md) is in Ukrainian;
the decisions log is in English.

## Status

Work in progress, backend first. The plan is split into stages and small steps in
[TZ.md](TZ.md) (in Ukrainian); each step is one commit.

- **Done:** stage 1, the backend skeleton (registration and login with JWT, users and roles,
  error handling, Swagger, Docker, CI); stage 2 steps 2.1–2.8: languages, category tree,
  products with drafts and publication, colour and size dictionaries, product variants,
  the same model in other fabrics, new arrivals and recommendations, photos by colour;
  error messages in the request language (2.13).
- **Next:** filters and search.
- **Later:** cart and orders, Stripe payment, admin panel, frontend (React or Vue, not chosen yet).

## Stack

- **Backend:** Java 21, Spring Boot 4, Spring Security (JWT), Spring Data JPA, PostgreSQL,
  Liquibase, MapStruct, springdoc-openapi, AWS SDK for S3 (RustFS locally)
- **Tests and quality:** JUnit, Testcontainers, Checkstyle, GitHub Actions
- **Planned:** Stripe Checkout, a frontend

## Structure

```
backend/            Spring Boot application
frontend/           web client (not started)
docker/             setup script of the local photo storage
scripts/smoke/      smoke scenarios run against the live app
docs/               requirements log; step specs from 2.4 on
TZ.md               step-by-step specification (Ukrainian)
PLAN.md             project plan and decisions (Ukrainian)
CLAUDE.md           working rules for Claude Code in this repository
.claude/            Claude Code agents and skills used in the workflow
```

## How I work

The process grew with the project: steps 1.1–2.2 were checked by hand, step 2.3 got the first
independent review and smoke run, and from step 2.4 on every step goes through the full loop:

1. **TZ step.** The step and its acceptance checks are written in [TZ.md](TZ.md); the stage is
   detailed only right before it starts. Background decisions are in [PLAN.md](PLAN.md),
   client answers in the [requirements log](docs/requirements-log.md).
2. **Spec.** The `/architect` skill turns the step into a spec in `docs/specs/`: API, migration,
   edge cases, acceptance criteria. Business questions go to me, and to the client through me.
3. **Spec critique.** The `spec-critic` agent reads the spec with a clean context and lists
   the places that can be read two ways. I decide them before any code is written.
4. **Implementation** from the spec, with integration tests.
5. **Review.** The `reviewer` agent checks the diff against the spec.
6. **Smoke report.** `scripts/smoke/run.ps1` runs the step's scenario on the live app and
   prints a table of requests, expected and actual results.
7. **My review** of the report and of a few points only a human can judge (error texts,
   response shape for the frontend).
8. **Commit:** one step, one commit, Conventional Commits.

**Where AI fits.** Claude Code is my pair programmer: it drafts the step specs, writes the code
and runs the checks above. The requirements and the decisions stay with me: I interviewed the
client and decide every open question. I wrote the step-by-step spec myself, using Claude to
detail individual development steps and to polish the wording. The loop is there so that no
AI output is taken on trust: the clean-context review, the smoke run and my own review all come
before a commit. Every commit lists Claude as a co-author on purpose, to show how the code was
written. The rules Claude Code follows are in [CLAUDE.md](CLAUDE.md); the skill and agents are
in [.claude/](.claude/).

## Running locally

### Requirements

- Docker with Docker Compose
- JDK 21 (e.g. Temurin), only for option 2b; option 2a needs Docker only

### 1. Configure

Copy the sample file:

```bash
cp .env.sample .env              # PowerShell: Copy-Item .env.sample .env
```

`.env` is not committed. Fill in the empty keys:

| Key | Required | Value |
|-----|----------|-------|
| `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD` | yes | any values; the Postgres container is created with them |
| `JWT_SECRET` | yes | at least 32 characters, e.g. `openssl rand -base64 48`; the app does not start without it |
| `STORAGE_ACCESS_KEY`, `STORAGE_SECRET_KEY` | yes | any values; the photo storage container is created with them |
| `DB_HOST` / `DB_PORT` | for option 2b | `localhost` / `5433` (option 2a sets them itself) |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | no | first admin account, created on startup if missing; without it there is no admin |

The other keys in `.env.sample` already have working values.
`LIQUIBASE_CONTEXTS` stays empty; set it to `dev` to get demo colors in an empty database.

### 2a. Everything in Docker

```bash
docker compose up --build
```

The app waits for a healthy Postgres, applies Liquibase migrations and starts on
`http://localhost:8080` (change the host port with `APP_PORT` in `.env`).

### 2b. Database and photo storage in Docker, app with Maven

```bash
docker compose up -d postgres storage storage-init   # plain "up -d" would start the app container too
cd backend
./mvnw spring-boot:run           # PowerShell: .\mvnw.cmd spring-boot:run
```

`storage-init` creates the bucket for photos and exits; that is normal. Without the storage the
app still starts and shows the catalogue, only uploading photos answers 503.

`.env` is picked up automatically, from both the repository root and `backend/`.
In IntelliJ IDEA you can run `ShopApplication` instead of the last command.

### 3. Check

- Health: <http://localhost:8080/actuator/health>
- Swagger UI: <http://localhost:8080/swagger-ui.html>.
  Log in with `POST /auth/login`, press **Authorize** and paste the token (without `Bearer `).

## Tests and code style

```bash
cd backend
./mvnw verify
```

Runs Checkstyle and all tests. Integration tests start PostgreSQL and RustFS via Testcontainers,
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
  its own Postgres and photo storage from Testcontainers: an empty database on every run, the dev database is
  not touched. Docker must be running.
- The admin is created from a random password generated for the run and kept nowhere;
  `ADMIN_*` from `.env` is not used. A regular user is registered by the script.
  None of this is in the jar: it all lives in `src/test` and `scripts/`.
- Prints a table `# | ref | request | what and why | expected | got | ✅/❌` and the bodies
  of failed rows and error responses; the report and the app log are in `backend/target/smoke/`.
  Exit code 1 if any row failed. The script stops only the process tree it started.

## License

No license is granted: all rights reserved.
