# AGENTS.md

Repository status: Phases 0–4 of `docs/ROADMAP.md` and Phase 5 of `docs/ROADMAP_V2.md`
are implemented (Phase 5 verified 2026-12-18). `backend/` is a working Spring Boot API and
`frontend/` is a complete Vue 3 UI for both staff and readers, with backend/frontend test
suites and a hardened Playwright smoke test. `docs/` remains the source of truth;
`docs/PROGRESS.md` records what shipped and how it was verified.

## Sources of truth

- `docs/API.md` — REST contract: paths, roles, payloads, status/error codes. Most specific source for API behavior.
- `docs/DB_SCHEMA.sql` — reference MySQL 8 DDL, seed data, queries. Most specific source for tables, columns, constraints, indexes.
- `docs/ROADMAP.md` — historical v1 stack, layering, milestones and progress checkboxes.
- `docs/ROADMAP_V2.md` — forward plan (Phases 5–12) and current progress checkboxes.
- `docs/PROGRESS.md` — status board and per-phase delivery/verification log; update it when a
  phase completes.
- When changing a feature, keep all three aligned; a schema change normally needs a matching API example and a Flyway migration.

## Stack

Java 17 + Spring Boot 3 (Web, Spring Data JPA, Spring Security/JWT, Validation,
Actuator), MySQL 8, Maven Wrapper, Lombok, springdoc-openapi. Frontend: Vue 3 + Vite +
Pinia + Element Plus + ECharts, with a Playwright smoke test for the browser journey.

## Contract details that are easy to get wrong

- Base path `/api/v1`; every response is `{"code":0,"message":"OK","data":...}`. Business codes and their HTTP statuses are in API.md §1.4 (`0` = success).
- Pagination is 1-based: `page` defaults to 1, `size` 1–100. Response is `content/page/size/totalElements/totalPages`, not Spring Data's raw `Page` JSON (`number`, `pageable`).
- DB columns use `snake_case`; JSON uses `camelCase`. Dates `yyyy-MM-dd`; timestamps ISO-8601 in `Asia/Shanghai`; money `DECIMAL(10,2)`.
- Roles: READER < LIBRARIAN < ADMIN; endpoint tables give the minimum role. Only ADMIN deletes books/categories or toggles reader status.
- Reader-scoped endpoints (`/borrows/my`, `/borrows/{id}/renew`, `/fines/my`) take the reader from the JWT, never from a request parameter.
- Borrow/return are single transactions. `BookRepository.findByIdForUpdate` locks the book row (`SELECT ... FOR UPDATE`) before changing `available_stock`; `ReaderRepository.findByIdForUpdate` serialises quota checks. Do not replace these with plain `findById`.
- Circulation rules live in `library.*` (`loan-days`, `max-renew`, `fine-per-day`, `overdue-cron`) and bind to `LibraryProperties`.
- The 02:00 job (`OverdueJob` → `BorrowService.markOverdue`) flips `BORROWED` → `OVERDUE` and upserts `fine` rows.
- Reader listing/detail and `/reports/summary` are LIBRARIAN endpoints added for the UI; reader detail includes `activeBorrows`, and disabling a reader also disables its `sys_user` login. `ReaderController`/`ReportController` are the reference implementations.

## Running things

- Backend: `cd backend` then `.\mvnw.cmd spring-boot:run` (Windows) or `./mvnw spring-boot:run`. Dev profile defaults to port 8081 and MySQL `library_db` (`library` / `library123`).
- Tests: `cd backend && ./mvnw test` runs unit + MockMvc security-matrix tests; `./mvnw verify` adds MySQL 8 integration tests (`*IT`) and enforces the JaCoCo service-layer line gate (≥70%). Integration tests boot against schema `library_test` via Testcontainers when Docker is available, or an existing server from `TEST_DB_URL` / `TEST_DB_USERNAME` / `TEST_DB_PASSWORD`.
- Frontend: `cd frontend`, `npm install`, `npm run dev` (Vite proxies `/api` to port 8081). If 5173 is taken, Vite picks 5174; the backend dev CORS default allows both via `FRONTEND_ORIGIN`. `npm test` runs the Vitest baseline, `npm run lint` and `npm run build` are part of the pre-merge checks.
- Browser smoke test: backend and `npm run dev` running, then `cd frontend` and `npm run smoke`. It uses `playwright-core` with an installed Chrome/Chromium/Edge (`E2E_BROWSER_PATH` to override; `E2E_BROWSER` legacy alias still works) and defaults to `http://localhost:5174`; set `E2E_BASE_URL` if Vite is elsewhere. It covers register, login, catalogue/category/book CRUD, circulation lend/renew/return, overdue/fines, reader edit/disable, logout and zh-CN, waits on API responses, and cleans up smoke records. `E2E_SCREENSHOT_DIR` writes screenshots; a failed run writes `frontend/e2e-failure.png`.
- Flyway migrations run on startup from `backend/src/main/resources/db/migration` (V1 baseline, V3 query indexes); the dev-only seed password update lives in `backend/src/main/resources/db/dev/V2__real_seed_passwords.sql` and is loaded only by the `dev` profile. `docs/DB_SCHEMA.sql` `DROP TABLE`s everything — never point it at data you care about.
- Build: `.\mvnw.cmd clean package` (backend), `npm run build` (frontend). No CI workflow yet.

## Layout

- `backend/src/main/java/com/library/{controller,service,repository,entity,dto,config,security,common,scheduler}`
- Backend tests: unit tests under `src/test/java/com/library/{common,controller,security,service}`,
  MySQL integration tests under `src/test/java/com/library/integration`.
- `frontend/src/{api,assets,components,i18n,layouts,router,stores,test,utils,views}`; views are
  grouped by domain (`auth`, `books`, `circulation`, `fines`, `portal`, `readers`, `reports`)
  and components by domain (`book`, `borrow`, `common`, `reader`). `portal/` holds the
  reader-facing pages (my borrows, my fines, profile); `readers/` is the staff
  reader-management page. `i18n/locales` holds the `en` / `zh-CN` bundles; `test/` holds the
  Vitest setup and mount helper; `vitest.config.js` is at the frontend root.
- `frontend/scripts/smoke-e2e.mjs` is the end-to-end browser check (`npm run smoke`).
- `~$综合实践.docx` is a Word lock/temp file, not project content; ignore it.
