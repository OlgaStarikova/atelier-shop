# Atelier Shop — технічне завдання (покрокове)

Основа: [PLAN.md](PLAN.md). Тут те саме, розкладене на маленькі кроки, кожен з перевіркою.

## Правила роботи

1. Один крок = одна невелика завершена зміна = один коміт.
2. Після кожного кроку: що зроблено → як перевірити → перевіряємо разом → лише тоді наступний крок.
3. Кожен крок має **критерій готовності** (✔). Поки він не виконаний, крок не закритий.
4. Наступний етап детально розписуємо перед його стартом. Зараз детально розписаний лише етап 1.
5. Статус кроку: ⬜ не почато · 🔄 у роботі · ✅ перевірено.

---

## Етап 1. Каркас бекенду

Мета: порожній, але «справжній» бекенд. Збирається, стартує з Postgres і MinIO, тести і CI зелені, реєстрація і логін працюють.

### 1.1 ✅ Репозиторій
- 1.1.1 `git init`, гілка `main`.
- 1.1.2 Структура: `backend/`, `frontend/` (поки порожня), `PLAN.md`, `TZ.md`, `README.md` (коротко: що це, стек, як запустити).
- 1.1.3 `.gitignore`: Java/Maven (`target/`), IDE (`.idea/`, `*.iml`), Node (`node_modules/`, `dist/`), `.env`, `.env.*` (крім `.env.sample`), `logs/`, `.claude/`.
- 1.1.4 Якщо вирішимо: репозиторій на GitHub, далі робота через гілки + PR.
- ✔ `git status` показує тільки потрібні файли; перший коміт.

### 1.2 ✅ Каркас Spring Boot
- 1.2.1 Згенерувати через start.spring.io: Maven, Java 21, **Spring Boot 4.1.2** (остання стабільна на 19.11.2026; 4.2 ще RC).
  Залежності: Web MVC, Security, Data JPA, Validation, PostgreSQL Driver, Liquibase, Lombok, Actuator, Testcontainers.
- 1.2.2 Додати вручну: MapStruct (+ `lombok-mapstruct-binding`), jjwt 0.12+, springdoc-openapi 3.x.
  S3 і Stripe не додаємо, вони знадобляться пізніше.
- 1.2.3 Пакет: `studio.gavrilova.shop` (від домену `gavrilova.studio`; змінимо, якщо домен буде інший).
- 1.2.4 IntelliJ: SDK проєкту `temurin-21` з `~/.jdks`.
- ✔ `./mvnw -v` показує Java 21; `./mvnw compile` зелений.

### 1.3 ✅ Локальне оточення: Postgres
- 1.3.1 `docker-compose.yml`: `postgres:18` (з volume і healthcheck, порт хоста `DB_PORT`, за замовчуванням 5433). Сервіс `app` додамо в 1.10.
  S3-сховище для фото перенесено в 2.4: публічних образів MinIO-сервера більше немає (Docker Hub і quay.io), альтернативу (напр. RustFS) обираємо там.
- 1.3.2 `.env.sample` з усіма змінними без значень; `.env` локально (не в git).
- 1.3.3 `application.properties`: datasource з env, `ddl-auto=validate`, `open-in-view=false`, `hibernate.jdbc.time_zone=UTC`, Liquibase changelog, `spring.config.import=optional:file:.env[.properties]`.
- 1.3.4 Порожній `db.changelog-master.yaml`.
- ✔ `docker compose up -d` → `postgres` healthy; застосунок стартує з IntelliJ; `GET /actuator/health` повертає `UP`; у БД з'явилися таблиці Liquibase (`databasechangelog`).

### 1.4 ✅ Тестова інфраструктура
- 1.4.1 Testcontainers 2.x: `PostgreSQLContainer` + `@ServiceConnection` у спільному тестовому конфігу.
- 1.4.2 Тест: контекст піднімається, міграції застосовуються.
- ✔ `./mvnw verify` зелений без запущеного docker-compose (Testcontainers сам піднімає Postgres).

### 1.5 ✅ Якість коду і CI
- 1.5.1 `checkstyle.xml` з book-store, плагін у фазі `validate`/`compile`.
- 1.5.2 `.github/workflows/ci.yml`: JDK 21, `./mvnw verify` у `backend/`.
- ✔ Локально `./mvnw verify` проходить разом з checkstyle; на GitHub CI зелений (якщо є репозиторій).

### 1.6 ✅ Помилки і логування
- 1.6.1 Ієрархія винятків: `AppException` → `EntityNotFoundException`, `RegistrationException`, `ConflictException` (решта по мірі потреби).
- 1.6.2 `GlobalExceptionHandler` на `ProblemDetail`: 404 / 400 (зі списком полів) / 401 / 403 / 409 / 500 без деталей (PLAN 2.4).
- 1.6.3 Логування: стандартний Logback, консоль; рівні в `application.properties`.
- 1.6.4 `LoggingAspect` для сервісів: вхід і вихід на рівні DEBUG без аргументів, винятки на WARN/ERROR.
- ✔ Тести (MockMvc): неіснуючий ресурс → 404 у форматі ProblemDetail; невалідний запит → 400 з полями.

### 1.7 ✅ Користувачі й ролі: міграції та сутності
- 1.7.1 Міграції за конвенціями (PLAN, розділ 3):
  `001-create-users` (email з частковим unique, `created_at` / `updated_at`, `is_deleted`),
  `002-create-roles` (`varchar` + `CHECK`), `003-create-users-roles` (складений PK),
  `004-insert-roles` (без явних `id`).
- 1.7.2 Сутності `User`, `Role`, репозиторії.
- ✔ Застосунок стартує (`validate` пройшов); тест репозиторію: збереження і пошук користувача; у psql видно `CHECK`, PK і індекси.

### 1.8 ✅ Безпека: реєстрація і логін (JWT)
- 1.8.1 Перенести з book-store: `JwtUtil` (переписати під jjwt 0.12), `JwtAuthenticationFilter`, `CustomUserDetailsService`, `AuthenticationService`, `FieldMatch`.
- 1.8.2 `SecurityConfig` під Security 7: stateless, CORS з `APP_FRONTEND_URL`, публічні `/auth/**`, `/actuator/health`, swagger; решта за ролями.
- 1.8.3 `POST /auth/register`, `POST /auth/login`, `GET /users/me`.
- 1.8.4 Перший адмін створюється при старті з `ADMIN_EMAIL` / `ADMIN_PASSWORD`, якщо його ще немає.
- 1.8.5 `JWT_SECRET` тільки з env.
- ✔ Інтеграційні тести: реєстрація → логін → `/users/me` з токеном = 200; без токена = 401; повторний email = 409; невалідні дані = 400.

### 1.9 ✅ Документація API
- 1.9.1 springdoc + `OpenApiConfig` з JWT-схемою (кнопка Authorize).
- ✔ Swagger UI відкривається; через нього можна зареєструватися, залогінитись і викликати `/users/me`.

### 1.10 ✅ Запуск у Docker
- 1.10.1 `Dockerfile` (multi-stage, `eclipse-temurin:21`, layered jar).
- 1.10.2 Сервіс `app` у `docker-compose.yml` (залежить від healthy postgres; сховище додамо в 2.4).
- 1.10.3 `README.md`: як запустити локально і в Docker.
- ✔ `docker compose up --build` → `/actuator/health` UP; реєстрація і логін через Swagger працюють.

**Етап 1 закрито, коли** всі кроки ✅ і `./mvnw verify` зелений.

---

## Етап 2. Каталог *(деталізуємо перед стартом)*
- 2.1 Дерево категорій: міграція, сутність, публічний GET (дерево), адмінський CRUD.
- 2.2 Товари: міграція, сутність, публічні список і картка, адмінський CRUD.
- 2.3 Варіанти товару (розмір, колір, ціна, залишок).
- 2.4 Фото: S3-сумісне сховище (локально в `docker-compose`, вибір замість MinIO), завантаження (тип і розмір перевіряються), кілька фото на товар.
- 2.5 Фільтри і пошук (Specification): категорія з підкатегоріями, ціна, розмір, колір; пагінація, сортування.
- 2.6 Тестові дані для dev (`context: dev`).
- 2.7 Фронтенд: вибір фреймворку (відкрите питання) → каркас → меню-дерево, список, картка з вибором варіанту.

## Етап 3. Кошик і замовлення *(деталізуємо перед стартом)*
- 3.1 Кошик на варіантах (додати, змінити, видалити тільки свій елемент), перевірка залишків.
- 3.2 Оформлення: доставка, телефон, побажання / мірки; знімок у `order_items`; ціна тільки з БД; списання залишку.
- 3.3 Статуси і дозволені переходи; «мої замовлення».
- 3.4 Telegram-сповіщення через `RestClient` / `@HttpExchange`.
- 3.5 Фронтенд: кошик, оформлення, мої замовлення.

## Етап 4. Оплата Stripe *(деталізуємо перед стартом)*
- 4.1 `Payment` → `Order`; Checkout Session з кількома LineItem, EUR, суми в центах.
- 4.2 Webhook з перевіркою підпису, ідемпотентність, `PAID` + Telegram.
- 4.3 Фронтенд: редірект на Stripe, сторінки «успішно» / «скасовано».
- 4.4 Перевірка через Stripe CLI (`stripe listen`), тестові картки.

## Етап 5. Адмінка *(деталізуємо перед стартом)*
- 5.1 Товари, варіанти, фото, категорії.
- 5.2 Замовлення: список, фільтр за статусом, зміна статусу.

## Етап 6. Запуск *(деталізуємо перед стартом)*
- 6.1 Юридичні сторінки (Terms, Privacy, реквізити), позначка «під замовлення».
- 6.2 i18n (LV / EN, можливо RU).
- 6.3 Деплой, домен, продакшн-сховище фото, бекапи БД.
