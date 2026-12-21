# Library Management System

Web-based library management system covering the full circulation lifecycle:
catalogue → borrow → return → inventory, with role-based access for readers,
librarians and admins.

**Stack:** Java 17 · Spring Boot 3 · MySQL 8 · Vue 3 + Vite · Element Plus · ECharts

**Status:** Phases 0–5 of the roadmap are complete — the API, the Vue UI for staff and
readers, and the test/quality baseline are implemented. Phase 6 (production readiness) is
next. Delivery notes and verification results are in [`docs/PROGRESS.md`](docs/PROGRESS.md).

## Repository layout

```
.
├── backend/                          # Spring Boot REST API (Maven)
│   ├── src/main/java/com/library/
│   │   ├── common/                   # ApiResponse, pagination, errors, sorting
│   │   ├── config/                   # Security/CORS, OpenAPI, LibraryProperties
│   │   ├── controller/               # REST endpoints
│   │   ├── dto/                      # Request/response DTOs by domain
│   │   ├── entity/                   # JPA entities and enums
│   │   ├── repository/               # Spring Data JPA repositories
│   │   ├── scheduler/                # OverdueJob (02:00 scan)
│   │   ├── security/                 # JWT filter/service, handlers, principal
│   │   └── service/                  # Service interfaces + impl/ implementations
│   ├── src/main/resources/           # application*.yml, Flyway db/migration,
│   │                                 # dev-only seed migration in db/dev
│   └── src/test/java/com/library/    # common/, controller/, security/, service/ unit tests;
│                                     # integration/ MySQL scenario tests
├── frontend/                         # Vue 3 SPA (Vite, Vitest)
│   ├── scripts/                      # smoke-e2e.mjs browser smoke test
│   ├── public/                       # Static assets served as-is
│   ├── vitest.config.js              # Vitest + jsdom configuration
│   └── src/
│       ├── api/                      # Axios modules per resource
│       ├── assets/                   # Global styles
│       ├── components/               # book/, borrow/, common/, reader/ components
│       ├── i18n/                     # vue-i18n setup and en / zh-CN locales
│       ├── layouts/                  # MainLayout.vue
│       ├── router/                   # Routes + role guards
│       ├── stores/                   # Pinia user store
│       ├── test/                     # Vitest setup and mount helper
│       ├── utils/                    # request, auth, errors, formatting, query params
│       └── views/                    # auth/, books/, circulation/, fines/,
│                                     # portal/ (reader pages), readers/, reports/,
│                                     # NotFoundView.vue
├── docs/
│   ├── API.md                        # REST contract: paths, roles, payloads, error codes
│   ├── DB_SCHEMA.sql                 # MySQL 8 DDL + seed data + reference queries
│   ├── PROGRESS.md                   # Phase status and delivery/verification log
│   ├── ROADMAP.md                    # Historical v1 stack and milestones
│   ├── ROADMAP_V2.md                 # Forward plan (Phases 5–12)
│   └── screenshots/                  # Phase 4 UI captures
├── docker-compose.yml                # MySQL 8 service (backend/frontend added in Phase 6)
├── .env.example                      # Environment template — copy to .env
└── README.md
```

`docs/` is the source of truth: keep `API.md` and `DB_SCHEMA.sql` aligned with
any feature change.

## Prerequisites

| Tool | Version |
| --- | --- |
| JDK | 17 (LTS) |
| Maven | 3.9+ — or use the bundled `backend/mvnw` |
| Node.js | 20+ (npm 10+) |
| MySQL | 8.0+ — local install or Docker |
| Docker | optional, for `docker compose` |

## Quick start

### 1. Database

Option A — Docker:

```bash
cp .env.example .env
docker compose up -d mysql
```

The container executes `docs/DB_SCHEMA.sql` on first start (tables + seed data).

Option B — local MySQL 8: create the database and run the schema manually:

```bash
mysql -u root -p < docs/DB_SCHEMA.sql
```

Seeded passwords in `docs/DB_SCHEMA.sql` are **placeholders**; the dev-only Flyway
migration `backend/src/main/resources/db/dev/V2__real_seed_passwords.sql` replaces them
with working BCrypt hashes for the development password `ChangeMe123!`
(accounts: `admin`, `librarian01`, `reader2026`). It is loaded only by the `dev` profile;
`test` and `prod` run `classpath:db/migration` only and never apply the published dev
password hashes.

### 2. Backend

```bash
cd backend
./mvnw spring-boot:run                 # defaults to the dev profile
```

Flyway runs on startup. Against the seeded schema it creates a baseline entry
(`V1`) without re-running the script; against an empty database it applies
`V1__baseline_schema.sql` (tables + seed data).

- API base URL: `http://localhost:8081/api/v1`
- Health check: `http://localhost:8081/actuator/health`
- OpenAPI UI: `http://localhost:8081/swagger-ui.html`

Environment overrides (see `.env.example`): `DB_URL`, `DB_USERNAME`,
`DB_PASSWORD`, `JWT_SECRET`, `SERVER_PORT`. The dev port defaults to `8081`
to avoid clashing with other local services.

### 3. Frontend

```bash
cd frontend
npm install
npm run dev                            # http://localhost:5173 (5174 if 5173 is taken)
```

Vite proxies `/api` to `http://localhost:8081` in development. The backend dev
profile allows CORS from both `5173` and `5174`; override with `FRONTEND_ORIGIN`
for other ports or hosts.

Pages:

- **Staff:** dashboard (KPIs and ECharts reports), catalogue, book detail, circulation
  desk (lend / return / renew), overdue loans, readers, fines.
- **Reader:** catalogue, my borrows, my fines, profile.
- **Public:** login and reader self-registration.

Sign in with `admin` / `librarian01` / `reader2026`, password `ChangeMe123!`.

## Build

```bash
cd backend && ./mvnw clean package     # produces target/library-backend-0.1.0.jar
cd frontend && npm run build           # produces dist/
```

## Tests

Backend (Maven; Java 17):

```bash
cd backend
./mvnw test                            # unit tests + MockMvc security matrix (surefire)
./mvnw verify                          # also runs integration tests (failsafe) + JaCoCo gate
```

- Unit tests use Mockito and cover every service, security helper, sort resolver and error
  handler. `SecurityMatrixTest` exercises all documented endpoints × roles (anonymous,
  READER, LIBRARIAN, ADMIN) through the real filter chain.
- Integration tests (`*IT`) run against MySQL 8. By default they start a Testcontainers
  `mysql:8.0.45` container (requires Docker). To use an existing MySQL 8 server instead,
  point `TEST_DB_URL` at a schema the user may reset, e.g.:

  ```bash
  TEST_DB_URL='jdbc:mysql://127.0.0.1:3308/library_test?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true&useSSL=false' \
  TEST_DB_USERNAME=library TEST_DB_PASSWORD=... ./mvnw verify
  ```

  The integration base class wipes and re-migrates the target schema per run and resets
  mutable tables before each test.
- JaCoCo enforces ≥ 70 % line coverage over `com.library.service.**` on `verify`; the report
  is written to `target/site/jacoco/index.html`.

Frontend (Node 20+):

```bash
cd frontend
npm test                               # Vitest: utils, stores, router, forms, tables
npm run lint                           # ESLint
npm run build                          # production build
```

Browser smoke test (requires the backend and a running dev server):

```bash
cd frontend
npm run smoke                          # defaults to http://localhost:5174
```

It drives an installed Chrome/Chromium/Edge through `playwright-core` (`E2E_BASE_URL`,
`E2E_BROWSER_PATH` and `E2E_SCREENSHOT_DIR` override the defaults) and covers the full
journey: zh-CN locale switch, reader registration/profile/logout, librarian login/dashboard,
catalogue search, category and book CRUD, circulation lend/renew/return, overdue and fines
pages, admin reader edit/disable, cleanup as admin, and the reader portal. The run waits on
API responses, cleans up smoke books/categories/loans before and after the run, and ignores
`frontend/e2e-failure.png` (written only on failure). Self-registered smoke reader accounts
are disabled at the end because readers cannot be deleted yet.

## Conventions

- Base path `/api/v1`; every response is `{"code":0,"message":"OK","data":...}`.
- Pagination is 1-based; response: `content/page/size/totalElements/totalPages`.
- DB columns `snake_case`, JSON `camelCase`; timestamps ISO-8601 in `Asia/Shanghai`.
- Branch strategy: `main` / `develop` / `feature/*`; Conventional Commits.

## Documentation

- [API reference](docs/API.md)
- [Database schema](docs/DB_SCHEMA.sql)
- [Progress log](docs/PROGRESS.md)
- [Roadmap](docs/ROADMAP.md)
