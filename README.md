# Library Management System

Web-based library management system covering the full circulation lifecycle:
catalogue → borrow → return → inventory, with role-based access for readers,
librarians and admins.

**Stack:** Java 17 · Spring Boot 3 · MySQL 8 · Vue 3 + Vite · Element Plus · ECharts

**Status:** Phases 0–4 of the roadmap are complete — the API and the full Vue UI for staff
and readers are implemented. Phase 5 (testing and quality) is next. Delivery notes and
verification results are in [`docs/PROGRESS.md`](docs/PROGRESS.md).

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
│   ├── src/main/resources/           # application*.yml, Flyway db/migration
│   └── src/test/java/com/library/    # service/ unit tests, integration/ MySQL tests
├── frontend/                         # Vue 3 SPA (Vite)
│   ├── scripts/                      # smoke-e2e.mjs browser smoke test
│   ├── public/                       # Static assets served as-is
│   └── src/
│       ├── api/                      # Axios modules per resource
│       ├── assets/                   # Global styles
│       ├── components/               # book/, borrow/, reader/ reusable components
│       ├── layouts/                  # MainLayout.vue
│       ├── router/                   # Routes + role guards
│       ├── stores/                   # Pinia user store
│       ├── utils/                    # request, auth, formatting, query params
│       └── views/                    # auth/, books/, circulation/, fines/,
│                                     # portal/ (reader pages), readers/, reports/
├── docs/
│   ├── API.md                        # REST contract: paths, roles, payloads, error codes
│   ├── DB_SCHEMA.sql                 # MySQL 8 DDL + seed data + reference queries
│   ├── PROGRESS.md                   # Phase status and delivery/verification log
│   ├── ROADMAP.md                    # Stack, milestones, risks, definition of done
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

Seeded passwords in `docs/DB_SCHEMA.sql` are **placeholders**; Flyway migration
`V2__real_seed_passwords.sql` replaces them with working BCrypt hashes for the
dev-only password `ChangeMe123!` (accounts: `admin`, `librarian01`, `reader2026`).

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

```bash
cd backend && ./mvnw test              # 13 tests: borrow/return/renew rules, fines, overdue job
cd frontend && npm run lint            # ESLint
cd frontend && npm run build           # production build
```

The backend suite covers borrow / return / renew rules and fine calculation. Integration
tests run against a real MySQL schema named `library_test` (defaults in
`src/test/resources/application-test.yml`, overridable with `TEST_DB_URL`,
`TEST_DB_USERNAME`, `TEST_DB_PASSWORD`). Create it once:

```sql
CREATE DATABASE library_test CHARACTER SET utf8mb4;
GRANT ALL PRIVILEGES ON library_test.* TO 'library'@'%';
```

Coverage: concurrent borrows never drive `available_stock` negative, and the
overdue scan flips records and upserts fines.

Browser smoke test (requires the backend and a running dev server):

```bash
cd frontend
npm run smoke                          # defaults to http://localhost:5174
```

It signs in as librarian and reader, exercises catalogue → lend → return → readers →
route guard, and checks the reader portal. It drives an installed Edge/Chrome through
`playwright-core` (`E2E_BASE_URL` and `E2E_BROWSER_PATH` override the defaults). The run
creates and returns one loan, so reset `borrow_record` afterwards for pristine seed data.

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
