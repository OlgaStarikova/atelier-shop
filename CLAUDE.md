# CLAUDE.md

Online shop for a fashion designer (Latvia). Backend: Java 21, Spring Boot 4.1, Spring Security (JWT),
Spring Data JPA, PostgreSQL, Liquibase, MapStruct. Frontend: not chosen yet (React or Vue).

- `PLAN.md`: project plan and decisions. `TZ.md`: step-by-step spec with step statuses.
- `README.md`: how to run locally.
- `REMINDERS.md`: notes for future stages. Read it before detailing a TZ stage.

## How we work

- Work follows `TZ.md` step by step; the full rules are in `TZ.md` → "Правила роботи".
  **One step = one small finished change = one commit.**
- When starting a step, mark it 🔄 in `TZ.md`.
- After a step: say what was done and how to check it, then wait. The user checks it by hand.
  Only after that mark the step ✅ in `TZ.md` and commit. Do not start the next step first.
- Detail the next TZ stage before starting it, not earlier. Check `REMINDERS.md` first and move
  what fits into `TZ.md` (delete it from `REMINDERS.md` then).
- `TZ.md` and `PLAN.md` are written in **Ukrainian**, one language per document.
  `README.md`, code, comments and commit messages are in English.

## Before writing code

- DB migration or entity → read `PLAN.md` §3 (DB conventions) first. Do not improvise:
  PK, dates, money, FK indexes, composite unique, soft-delete unique are all fixed there.
- Spring Boot 4 / Security 7 / Jackson 3 / Hibernate 7: if unsure about an API, check `PLAN.md`
  ("Spring Boot 4: що адаптувати") or the official docs. Do not write it from Spring Boot 3.x memory.

## Do not do without asking

- Add a dependency or change Spring Boot / Java versions in `pom.xml`.
- Choose the frontend stack.
- Change the shape of an existing API response.
- Edit a migration that is already committed.
- Touch `.env` or anything with secrets.
- `git push`, add a remote, create the GitHub repo.

## Build and test

- Do not touch the system `PATH` / `JAVA_HOME` (other projects use other JDKs).
  This project uses Temurin 21 from `~/.jdks/temurin-21.0.13`. Set it for the command only.
- Commands for the user to run are written for **PowerShell**:
  ```powershell
  cd backend
  $env:JAVA_HOME = "$HOME\.jdks\temurin-21.0.13"; .\mvnw.cmd verify
  ```
- `./mvnw verify` runs Checkstyle (`backend/checkstyle.xml`) and all tests. Integration tests
  use Testcontainers, so Docker Desktop must be running. CI runs the same command.
- Local run: `docker compose up -d postgres`, then `.\mvnw.cmd spring-boot:run` in `backend/`.
  Swagger UI: http://localhost:8080/swagger-ui.html. Secrets come from `.env` only.

## Before saying "done"

- `.\mvnw.cmd verify` is green.
- If migrations changed: on a clean DB (`docker compose down -v`, then up) the app starts
  and Liquibase applies everything.

## Backend conventions

Package `studio.gavrilova.shop`: `controller`, `service` (interface) + `service/impl`,
`repository`, `model`, `dto/<domain>`, `mapper` (MapStruct), `exception`, `validation`, `i18n`,
`config`, `security`.

- **Migrations:** Liquibase YAML in `db/changelog/changes/NNN-<what>.yml`, included in
  `db.changelog-master.yaml`. Never edit a migration that is already committed; add a new one.
- **Translations:** `@ElementCollection Map<String, XTranslation>` keyed by locale
  (`@MapKeyColumn`). Resolve with `TranslationResolver`; validate with `@SupportedTranslations`.
  Endpoints that take `?lang=` are marked `@Localized` (adds the parameter to Swagger).
- **Slugs:** validate with `@ValidSlug`.
- **Soft delete:** set the flag, do not call `repository.delete()` (that also drops element-collection
  translations).
- **Errors:** an unknown id in a request body is `BadRequestException` (400), an unknown id in the
  path is 404. Everything goes through the global exception handler.
- **Security:** public catalogue GETs are listed in `SecurityConfig.PUBLIC_GET_PATHS`.
- Money is `BigDecimal`. Do not log request arguments at INFO (passwords, personal data, GDPR).
- Spring Boot 4 specifics: Jackson 3 (`tools.jackson`), `@MockitoBean`, Security 7 lambda DSL.
  See `PLAN.md` for the full list.

## Git

- Solo project: commit to `main`, one TZ step per commit.
- Conventional Commits: `feat|fix|test|build|docs|refactor|chore: <what>`, with `(step N.M)`
  for TZ steps, e.g. `feat: add category tree (step 2.2)`.
- Do not push without an explicit command. CI on `main` must stay green.

## Style

- Reply to the user in Ukrainian.
- When guessing, say so explicitly ("not found in the repo, I assume…"); do not fake certainty.
