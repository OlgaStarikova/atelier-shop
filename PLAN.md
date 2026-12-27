# Atelier Shop — план проєкту

Інтернет-магазин для модельєра-швеї (Латвія).
Каталог: Чоловіче / Жіноче / Для дому → підрозділи (Спортивне, Класичне, …).
Картки товарів, кошик, замовлення, оплата на сайті.

**Стек:** Java 21+ (мінімум 17) + Spring Boot 4.x (остання minor на момент старту: 4.1 або 4.2, **не 4.0**) · PostgreSQL · Liquibase · фронтенд — **відкрите питання** (React + TS чи Vue 3 + TS; SPA чи SSR, див. «Відкриті питання»)

---

## 0. Головне рішення: як стартувати

**Не копіювати online-book-store цілком, а створити чистий каркас і переносити готові модулі за списком (розділ 1).**

Чому:
- Усі три проєкти на Spring Boot 3.2.3, і в усіх стоять MySQL-налаштування, а в `pom.xml` є зайве: `h2`, `mysql-connector-j`, `spring-boot-docker-compose`, дубль `validation-api`, ручна версія `spring-security-web`.
- Пакети все одно перейменовувати, а предметну область (Book → Product з варіантами і деревом категорій) все одно переписувати.
- Міграції під Postgres пишемо заново за новими конвенціями (розділ 3). Старі MySQL-міграції book-store не підходять.

Як:
1. Spring Initializr: Web, Security, Data JPA, Validation, PostgreSQL, Liquibase, Lombok, Testcontainers, (AOP).
   Плюс вручну: MapStruct, jjwt, springdoc, AWS SDK S3, stripe-java.
2. Переносимо файли за таблицею з розділу 1: копіюємо, перейменовуємо пакет і відразу виправляємо (розділ 2).

### Spring Boot 4: що адаптувати при перенесенні коду з 3.2
Spring Boot 3.5 (остання 3.x) втратив безкоштовну підтримку 30.06.2026, 4.0 втрачає 31.12.2026.
- **pom:** стартери стали модульними. Для Liquibase потрібен `spring-boot-starter-liquibase`: самого `liquibase-core` уже недостатньо, щоб міграції запускалися при старті. Стартер `web` тепер `webmvc`. springdoc 3.x. Testcontainers 2.x (нові назви артефактів, напр. `testcontainers-postgresql`). Прибрати закріплені версії Lombok 1.18.20 і `spring-security-web` 6.3.3.
- **Security 7:** `AntPathRequestMatcher` → рядкові `requestMatchers(...)` / `PathPatternRequestMatcher`. Лише lambda-DSL (у book-store вже так).
- **Jackson 3:** пакет `com.fasterxml.jackson` → `tools.jackson`. Анотації (`@JsonProperty` тощо) лишаються старими. Зачіпає лише код, що працює з `ObjectMapper` напряму. jjwt оновити до 0.12+ і перевірити, з яким Jackson він працює.
- **Тести:** `@MockBean` → `@MockitoBean`.
- **Hibernate 7 / JPA 3.2:** `@SQLDelete` / `@SQLRestriction` працюють. Перевірити попередження при старті.
- **Що взяти з нового:** `@HttpExchange`-клієнти (Telegram, за потреби Montonio), `@Retryable` / `@ConcurrencyLimit` для зовнішніх викликів, вбудоване версіонування API, null-safety анотації JSpecify.
- Офіційний гід: Spring Boot 4.0 Migration Guide (GitHub wiki spring-projects/spring-boot).

---

## 1. Звідки що беремо

Позначки: ✅ взяти майже як є · 🔧 взяти й виправити · ✏️ лише ідея або шаблон, пишемо заново

### Бекенд

| Модуль | Джерело | Файли | Вердикт |
|---|---|---|---|
| JWT, логін і реєстрація | book-store | `security/*` (`JwtUtil`, `JwtAuthenticationFilter`, `AuthenticationService`, `CustomUserDetailsService`), `AuthenticationController`, `UserServiceImpl` | 🔧 оновити jjwt 0.11 → 0.12 (змінився API), секрет брати лише з `.env` |
| SecurityConfig | book-store | `config/SecurityConfig` | 🔧 CORS тут уже обмежений, але origins брати з конфігу. Каталог зробити публічним (див. 2.2). Прибрати `AntPathRequestMatcher` і `httpBasic` |
| Ролі та користувачі | book-store | `User`, `Role`, `RoleRepository` | 🔧 enum → varchar + CHECK, складений unique у `users_roles` |
| Валідація паролів | book-store / food-order | `validation/FieldMatch*` | ✅ |
| Фото товарів (S3; локально RustFS) | book-store | `StorageConfig`, `StorageProperties`, `StorageService`, `FileUploadController`, сервіси `minio` + `minio-init` у `docker-compose.yml` (у нас `storage` + `storage-init`, образ `rustfs/rustfs:1.1.0`) | 🔧 перевіряти тип і розмір файлу, ключ без оригінальної назви файлу, кілька фото на товар |
| Пошук і фільтри | book-store | `repository/Specification*`, `BookSpecificationBuilder`, `spec/*` | ✅ механізм лишаємо, провайдери пишемо нові: ціна, розмір, колір, категорія з підкатегоріями |
| Кошик | book-store | `ShoppingCart`, `CartItem`, `CartServiceImpl`, `ShoppingCartController`, мапери | 🔧 `CartItem` → посилання на `ProductVariant`, перевірка залишків, виправити дірку в `deleteById` (2.2) |
| Замовлення | book-store | `Order`, `OrderItem`, `OrderServiceImpl`, `OrderMapper.cartToOrder` | 🔧 основа правильна: ціна береться з БД. Додати знімок назви, розміру і кольору, нові статуси, доставку |
| Варіанти товару | food-order | `dishes_sizes_prices`, `DishSizePrice` | ✏️ ідея для `ProductVariant(size, color, stock)`. Ціна у нас не зберігається у варіанті: ціна = `base_price` товару; за індивідуальними мірками — ціна «від», остаточну підтверджує модельєрка |
| Знімок даних у рядку замовлення | food-order | `order_item_ingreds` (назва і ціна значенням, не FK) | ✏️ ідея для `order_items` |
| Підсумки в `BigDecimal` | book-store `OrderMapper.getTotal` | | ✅ (у food-order логіка з помилками, звідти не брати) |
| Stripe Checkout | car-sharing | `StripeService`, `Payment`, `PaymentServiceImpl`, `PaymentController` | 🔧 суттєво переробити (2.3): переводити суми в центи, додати webhook, кілька LineItem, перевіряти власника |
| Telegram-сповіщення модельєрці | car-sharing | `NotificationService`, `NotificationTemplates`, `NotificationType` | 🔧 інтерфейс і шаблони взяти. Замість бібліотеки `telegrambots` (long-polling бот) — один HTTP-виклик `sendMessage` через `RestClient` (~30 рядків) |
| Обробка помилок | car-sharing + book-store | `GlobalExceptionHandler`, `AppException` + ієрархія; `CustomGlobalExceptionHandler` (помилки валідації) | 🔧 об'єднати в один обробник (2.4) |
| Логування методів | car-sharing | `logging/LoggingAspect` | 🔧 не логувати аргументи на рівні INFO: там паролі й персональні дані (GDPR) |
| Конфіг логування | car-sharing | `log4j2.xml` | ✏️ лишаємо стандартний Logback зі Spring Boot (менше залежностей). Логи йдуть у stdout для Docker. У `log4j2.xml` назви логерів з дефісами (`com.example.car-sharing-online`), тож вони ніколи не спрацьовували |
| `.env` / `.env.sample` | car-sharing | `spring.config.import=optional:file:.env[.properties]` | ✅ механізм |
| Тести | book-store + car-sharing | `@Sql`-скрипти в `test/resources/database/*`, розділення unit / integration | 🔧 Testcontainers через `@ServiceConnection` + `PostgreSQLContainer` замість `jdbc:tc:mysql` і `CustomMySqlContainer` |
| Liquibase | food-order | структура: один changeset на файл, номер, master з `include` | ✅ структура, але за конвенціями з розділу 3 |
| Dockerfile, CI, checkstyle | book-store / food-order | `Dockerfile` (multi-stage, layered jar), `.github/workflows/ci.yml`, `checkstyle.xml` | ✅ |

### Фронтенд (book-store `frontend/`, ~1700 рядків)

Це прототип з AI Studio. Варто брати **інфраструктуру**, а сторінки під атель'є переробляти: інший дизайн, варіанти товару, оформлення замовлення, оплата.

| Що | Вердикт |
|---|---|
| Vite + React 19 + TS + Tailwind 4 + react-router + zustand + axios + react-hook-form | ✅ |
| `api/client.ts` (axios + JWT + обробка 401), `store/authStore.ts`, `ProtectedRoute`, `AdminLayout` | 🔧 `baseURL` винести в `VITE_API_URL`; `ProtectedRoute` для `/admin` має перевіряти `isAdmin`, а не лише вхід |
| `pages/*`, `BookCard`, `Navbar` | ✏️ як шаблон структури |
| `@google/genai`, `express`, `dotenv`, `tsx`, `mockData.ts`, `metadata.json`, `.env.example` з `GEMINI_API_KEY`, назва `react-example`, коментарі про AI Studio у `vite.config.ts` | ❌ не переносити |
| `lib/AppContext.tsx` (229 рядків, дублює zustand) | ❌ кошик і каталог перевести на zustand або на запити до API |

---

## 2. Що виправити при перенесенні (знайдено в коді)

### 2.1 База даних
1. MySQL → PostgreSQL: драйвер, `datasource.url`, Testcontainers.
2. Enum: `varchar(20)` + `@Enumerated(STRING)` + `CHECK (... IN (...))` у міграції. **Не** нативний PG enum, бо його важко змінювати (додавання тільки через `ALTER TYPE ... ADD VALUE`, видалення й перейменування практично неможливі).
   Пастка з food-order: `Role` має MySQL-шний `columnDefinition = "enum(...)"`, а в БД колонка має PG-тип. Так не робити.
3. Прибрати `unique = true` з усіх enum- і status-колонок (`Order.status` у book-store; у food-order на всіх enum-полях).
4. Решта — див. конвенції в розділі 3.

### 2.2 Бекенд: безпека й логіка
1. 🔴 **Ціна тільки з БД.** У food-order ціна приходить з запиту клієнта (`OrderMapperUtil.mapCartItemRequestToOrderItem`). У book-store правильно (`cartToOrder` бере `book.getPrice()`), лишаємо цей підхід.
2. 🔴 **Каталог публічний.** У book-store `GET /books` і `/categories` вимагають роль `USER`. Для магазину `GET /products/**` і `/categories/**` мають бути в `permitAll`.
3. 🔴 **Кошик:** `CartServiceImpl.deleteById(id)` не перевіряє, чий це елемент кошика, тож будь-хто може видалити чужий. Видаляти лише за `id` + `cartId` поточного користувача (як уже зроблено в `update`).
4. 🔴 **Оплата:** у car-sharing `createPaymentSession` не перевіряє, що оренда належить поточному користувачу. Для замовлень перевіряти власника.
5. Перевірка наявності (`stock`) при додаванні в кошик і при оформленні. Під час оформлення списувати залишок у тій самій транзакції, з блокуванням рядка або атомарним `UPDATE ... WHERE stock >= ?`.
6. `quantity` у кошику: `@Positive` і верхня межа.
7. `OrderServiceImpl.update`: `EntityNotFoundException` замість `UsernameNotFoundException`. Зміну статусу перевіряти за дозволеними переходами, а не через `valueOf` будь-якого рядка.
8. `FetchType.EAGER` → `LAZY` + `@EntityGraph`, `spring.jpa.open-in-view=false`.
9. Завантаження фото: дозволені лише `image/jpeg|png|webp`, ліміт розміру, ключ `products/{uuid}.{ext}`.
10. CORS: origins з конфігу. `allowedOrigins("*")` з car-sharing не брати.

### 2.3 Оплата Stripe (car-sharing → переробити)
1. 🔴 **Суми:** у car-sharing `setUnitAmount(amount.longValue())`, тобто 50.00 € відправляється як 50 центів. Правильно: `amount.movePointRight(2).longValueExact()`. Назад: `BigDecimal.valueOf(cents, 2)`. Зберігати в БД в євро, `numeric(10,2)`.
2. **Webhook** `checkout.session.completed` з перевіркою підпису (`Webhook.constructEvent`, `STRIPE_WEBHOOK_SECRET`) ставить `PAID`. У car-sharing підтвердження йде через редірект `/success` під роллю `MANAGER`, так не робити. Редірект на фронт тільки показує сторінку.
3. Обробник webhook має бути ідемпотентним: повторна подія не змінює вже оплачене замовлення.
4. Кілька `LineItem`, по одному на позицію замовлення (назва, розмір, колір, кількість), валюта `eur`.
5. `success_url` / `cancel_url` з конфігу (`APP_FRONTEND_URL`), а не з поточного HTTP-запиту (`StripeUriBuilder`). У car-sharing `cancel_url` не передає `sessionId`, хоча обробник його вимагає.
6. `Stripe.apiKey` задавати один раз при старті. `StripeException` → `PaymentException` з логуванням, а не `System.out` + `RuntimeException`.
7. `Payment` прив'язаний до `Order`. Статуси `PENDING / PAID / CANCELLED / EXPIRED`.

### 2.4 Обробка помилок (об'єднати)
Один `@RestControllerAdvice` на основі `ProblemDetail` (вбудований у Spring 6):
- `EntityNotFoundException` → **404**. Зараз в обох проєктах повертається 400.
- Помилки валідації → 400 зі списком полів. Обробник з book-store вміє це через `ResponseEntityExceptionHandler`, а в car-sharing такі помилки падають у 500.
- `AccessDenied` → 403, `BadCredentials` → 401, `Registration` → 409, нестача товару → 409, `Payment` → 502 або 400, решта → 500 без деталей.
- Ієрархія винятків з `AppException` (car-sharing) лишається.

### 2.5 Секрети й репозиторій
- У всіх трьох проєктах `jwt.secret` закомічений (у `application.properties`, `docker-compose.yml` або `application.propertiesmy`). В Atelier: тільки `${JWT_SECRET}` з `.env`; `.env` у `.gitignore`, у репозиторії лише `.env.sample`.
- Адміна не класти в міграції з хешем пароля. Створювати при старті з `ADMIN_EMAIL` / `ADMIN_PASSWORD`, якщо його ще немає.
- Не логувати паролі, токени й персональні дані.

---

## 3. Конвенції БД (Liquibase + PostgreSQL)

| Тема | Правило |
|---|---|
| Структура | один changeset на файл, `NNN-опис.yml`, master з `include`. Changeset, що вже застосований, не редагувати: тільки новий |
| PK | `bigint` identity (`autoIncrement: true`) |
| Enum | `varchar(20)` + `CHECK` (див. 2.1) |
| Дати | `timestamptz`; у Java `Instant`; `hibernate.jdbc.time_zone=UTC`; часовий пояс `Europe/Riga` тільки для показу на фронті |
| Аудит | `created_at` / `updated_at` (`@CreationTimestamp` / `@UpdateTimestamp`) у товарах, замовленнях, платежах, користувачах |
| Гроші | `numeric(10,2)`, ніколи `decimal` без точності; у Java `BigDecimal`; в центи переводити лише на межі зі Stripe |
| Складений unique | окремий `addUniqueConstraint` з `columnNames: a, b` або складений PK. **Не** `unique: true` на кожній колонці з однаковою назвою: так виходять два окремі unique (помилка food-order) |
| Індекси | `createIndex` на кожен FK: Postgres не створює їх сам (`orders.user_id`, `order_items.order_id`, `products.category_id`, `product_variants.product_id`, `categories.parent_id`, `cart_items.cart_id`) |
| Seed-дані | без явного `id`. Якщо `id` потрібен, після вставки перезапустити identity (`ALTER TABLE … ALTER COLUMN id RESTART WITH N`). Тестові дані з `context: dev` |
| Boolean | `valueBoolean: false`, а не `value: 0` |
| Soft delete | `is_deleted boolean not null default false` + `@SQLDelete` + `@SQLRestriction`. Для унікальних полів (email, slug) — частковий індекс `WHERE is_deleted = false` |
| Знімок у замовленні | `order_items` зберігає `product_title`, `size`, `color`, `unit_price`, `quantity`, плюс FK на варіант (може бути NULL, якщо варіант видалили) |

### Чорнова модель
```
categories      (id, parent_id → categories, name, slug, sort_order, is_deleted)
products        (id, category_id → categories, title, slug, description,
                 base_price, made_to_order boolean, is_deleted, created_at, updated_at)
product_images  (id, product_id, color_id NULL, storage_key, sort_order)
product_variants(id, product_id, size, color, stock, sku,
                 UNIQUE(product_id, size, color))
shopping_carts / cart_items (variant_id, quantity)
orders          (id, user_id, status, total, phone, delivery_method, delivery_address,
                 pickup_point, customer_notes /* мірки, побажання */, created_at, updated_at)
order_items     (id, order_id, variant_id NULL, product_title, size, color,
                 unit_price, quantity)
payments        (id, order_id, status, session_id UNIQUE, session_url, amount, created_at)
```

---

## 4. Решта бізнес-вимог (без змін)

### Бекенд
- **Дерево категорій**: `Category.parent_id` (Жіноче → Спортивне). Товар належить одній кінцевій категорії.
- **Статуси замовлення**: `NEW → PAID → IN_PROGRESS → SHIPPED → DELIVERED`, + `CANCELLED`.
- **Дані доставки**: телефон, спосіб доставки (пакомат Omniva / DPD, кур'єр, самовивіз, фіксована ціна), адреса або пакомат, поле «побажання / мірки».
- **Telegram**: модельєрка отримує повідомлення «нове оплачене замовлення».

### Фронтенд
- Меню з деревом категорій, вибір розміру й кольору в картці товару.
- Оформлення замовлення → редірект на Stripe → сторінки «Оплата успішна / скасована».
- Адмінка: товари, варіанти, фото, категорії, замовлення зі зміною статусу.
- Мови: `react-i18next` (LV / EN, можливо RU). На старті 1–2 мови.

## 5. Вимоги ЄС (Латвія)
- Сторінки: Terms of Sale, Privacy Policy (GDPR), реквізити продавця.
- 14 днів на повернення для готових товарів. Речі **під мірки** звільнені від цього правила, тому позначати їх у картці («готовий» / «під замовлення») і в умовах продажу.
- Cookie-банер — лише якщо буде аналітика.
- ПДВ: ціни показуються кінцеві. Чи модельєрка платник ПДВ — уточнити.

## 6. Оплата
- **Stripe** підтримує Латвію. Картки, Apple Pay / Google Pay, Klarna, Revolut Pay вмикаються в дашборді без коду.
- Пізніше, за потреби, банківські лінки (Swedbank, SEB, Citadele, Luminor) через **Montonio** або **MakeCommerce**.

## 7. Структура
```
atelier-shop/
  backend/            Spring Boot + PostgreSQL
  frontend/           React + TypeScript + Vite
  docker-compose.yml  postgres + storage (+ storage-init) + backend
  .env.sample
```
Продакшн-сховище фото: будь-яке S3-сумісне (Cloudflare R2, Hetzner Object Storage). Змінюється лише конфіг.

## 8. Перша версія (спрощення)
- Замовлення **з реєстрацією** (як у book-store). Гостьове оформлення — пізніше.
- «Мірки» — текстове поле в замовленні.

---

## 9. Етапи

0. ~~Підготовка online-book-store~~ — **виконано**: PR #17 змерджений, робоче дерево чисте, `frontend/` закомічений, `.claude/` в `.gitignore`.
1. **Каркас** (≈1–2 дні)
   JDK 21 завантажити через IntelliJ тільки для цього проєкту, системну Java (PATH / JAVA_HOME) не чіпати. Збірка через `./mvnw`; Dockerfile і CI на `eclipse-temurin:21` / `java-version: 21`.
   Initializr → `backend/`; `docker-compose` (postgres; сховище фото — з 2.8); `.env.sample`; Dockerfile; CI; checkstyle.
   Перенести: security + JWT + users/roles, `FieldMatch`, обробник помилок (2.4), `LoggingAspect`, Testcontainers.
   Перші міграції: users, roles, users_roles. Підсумок: працюють реєстрація і логін, CI зелений.
2. **Каталог**
   Міграції categories (дерево), products, product_images, product_variants.
   Сервіси й контролери (публічний GET і адмінський CRUD), Specification-фільтри, S3-завантаження.
   Фронт: інфраструктура з book-store, меню-дерево, список, картка з вибором варіанту.
3. **Кошик і замовлення**
   Перенести кошик і `cartToOrder` з book-store під варіанти. Знімок у `order_items`, залишки, доставка, статуси.
   Telegram через `RestClient`. Фронт: кошик, оформлення, «мої замовлення».
4. **Оплата**
   `Payment` → `Order`; Stripe Checkout з кількома LineItem; webhook + ідемпотентність. Фронт: success / cancel. Тест через Stripe CLI (`stripe listen`).
5. **Адмінка**: товари, варіанти, фото, категорії, замовлення.
6. **Юридичні сторінки, i18n, деплой.**

## Відкриті питання
- Чи модельєрка платник ПДВ? (клієнтка уточнить)
- ~~Мови сайту?~~ → EN і RU; латиська поки не потрібна (2026-11-27).
- ~~Чи будуть речі під мірки, і як їх замовляють?~~ → так: стандартні S–XL, решта за мірками; покупець надсилає мірки й пошту, модельєрка надсилає пропозицію з ціною (див. REMINDERS.md).
- Доставка: Latvijas Pasts, FedEx (платно), поріг безкоштовної доставки задається в адмінці; тарифи (вага / розмір / країна) клієнтка внесе пізніше через адмінку. API тарифів у Latvijas Pasts немає (див. REMINDERS.md).
- Назва проєкту / домен.
- **Фронтенд-фреймворк:** React + TS чи Vue 3 + TS + Pinia. Окремо: SPA на Vite чи SSR (Next.js / Nuxt) для SEO сторінок товарів. Код від Gemini у будь-якому разі брати лише як ідеї. Бекенд від цього вибору не залежить.
- ~~Версія Spring Boot~~ → **вирішено: 4.x** (див. розділ 0).
