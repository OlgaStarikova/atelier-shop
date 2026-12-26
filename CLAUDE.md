# CLAUDE.md

Online shop for a fashion designer (Latvia). Backend: Java 21, Spring Boot 4.1, Spring Security (JWT),
Spring Data JPA, PostgreSQL, Liquibase, MapStruct. Frontend: not chosen yet (React or Vue).

- `PLAN.md`: project plan and decisions. `TZ.md`: step-by-step spec with step statuses.
- `README.md`: how to run locally.
- `REMINDERS.md`: notes for future stages. Read it before detailing a TZ stage.
  It is local only (gitignored: it holds client details); the public summary is
  `docs/requirements-log.md`. Keep that log in step when an answer moves or changes.
  A client answer moved into the log is written in English, without concrete amounts
  (prices, thresholds, rates): "set in the admin panel", "manual price".

## How we work

- Work follows `TZ.md` step by step; the full rules are in `TZ.md` → "Правила роботи".
  **One step = one small finished change = one commit.**
- When starting a step, mark it 🔄 in `TZ.md`.
- After a step: run the smoke check yourself (`scripts/smoke/run.ps1 -Step N.M`, scenario from
  the step's N.M.x and ✔ items in `TZ.md`, plus `REMINDERS.md` where relevant). Show the table
  `# | ref | request | what and why | expected | got | ✅/❌`, the bodies of ❌ and error
  responses, and 2–3 points only a human can judge (error texts, response shape for the
  frontend), each with the actual response. A ❌ is a bug: follow "Bugs". Then wait: the user
  reviews the table and the points, and only after that mark the step ✅ in `TZ.md` and commit.
  Do not start the next step first.
- Detail the next TZ stage before starting it, not earlier. Check `REMINDERS.md` first and move
  what fits into `TZ.md` (delete it from `REMINDERS.md` then).
- `TZ.md` and `PLAN.md` are written in **Ukrainian**, one language per document.
  `README.md`, `docs/requirements-log.md`, code, comments and commit messages are in English.

## Skills and agents

`/architect` is a skill (`.claude/skills/`): it works in this conversation and asks the user.
`spec-critic`, `reviewer` and `ai-eval-engineer` are agents (`.claude/agents/`): a clean context,
so they do not defend the decisions they did not see being made. Start an agent only when the
user asks for it or when the flow below says so.

Flow for a TZ step from 2.4 on:

1. `/architect N.M` writes the spec into `docs/specs/`, asking the user the business questions.
2. `spec-critic` reads it with a clean context and lists where it can be read two ways.
   Show the findings to the user; she decides them, then the spec is updated. No code before that.
3. The main session implements the step from the spec.
4. `reviewer` checks the diff against the spec. Fix its critical findings, then run it again
   (fresh, not the same instance).
5. Run the smoke check and show the report; the user reviews it, then ✅, commit and PR (see "Git").

`ai-eval-engineer` is for the AI consultant later, not part of this flow.

## Bugs

When the user reports a bug (for example, a ❌ in the smoke table):

1. **Reproduce.** State it in one line: "doing X, expected Y, got Z". If the report does not say
   that much, ask first.
2. **Pin it with a test first.** Write the smallest test that reproduces the bug and run it.
   It must fail on the assertion that encodes the expected behaviour; quote the failing line.
   A test that passes before the fix proves nothing: strengthen it. If the bug cannot be pinned
   by a test, say so instead of fixing by guess.
3. **Minimal fix.** Make that test pass with the smallest change, then `mvnw verify` is green.
   No drive-by refactoring: list anything else you noticed separately.
4. **Whose bug is it?** Check the TZ step / `docs/specs/`:
   - code bug: the criterion is right, the code violates it. Nothing else to change;
   - wording bug: the text allowed this behaviour. Propose the new wording;
   - gap: no criterion covers it. Propose a new ✔ item / AC.
   Change `TZ.md` or a spec only after the user confirms; show before / after.
5. Same symptom fixed before? Strengthen the existing test instead of adding a parallel one.

A bug in the step still in progress goes into that step's commit. A bug in a committed step gets
its own `fix: ...` commit.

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

Package `io.github.olgastarikova.ateliershop`: `controller`, `service` (interface) + `service/impl`,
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
  path is 404. Everything goes through the global exception handler. Error texts go through
  `ErrorMessage`, in `messages.properties` and `messages_ru.properties` at once.
- **Security:** public catalogue GETs are listed in `SecurityConfig.PUBLIC_GET_PATHS`.
- Money is `BigDecimal`. Do not log request arguments at INFO (passwords, personal data, GDPR).
- Spring Boot 4 specifics: Jackson 3 (`tools.jackson`), `@MockitoBean`, Security 7 lambda DSL.
  See `PLAN.md` for the full list.

## Git

- From step 2.5 on: one TZ step = one branch = one PR. Branch from an up-to-date `main` when the
  step starts (before the spec): `feat/N.M-<what>`, e.g. `feat/2.5-product-variants`.
- After the user's review and ✅: commit, then on her command push the branch and prepare the PR
  title (the step's commit message) and description (what changed, link to the spec, checks run).
  She opens the PR and does "Squash and merge" once CI is green, so `main` keeps one commit per
  step. Then update local `main` and delete the branch.
- A fix to a merged step: its own `fix/<what>` branch and PR. Small docs-only changes may go
  straight to `main`.
- Conventional Commits: `feat|fix|test|build|ci|docs|refactor|chore: <what>`, with `(step N.M)`
  for TZ steps, e.g. `feat: add category tree (step 2.2)`.
- Do not push (any branch) without an explicit command. CI on `main` must stay green.

## Style

- Reply to the user in Ukrainian.
- When guessing, say so explicitly ("not found in the repo, I assume…"); do not fake certainty.
