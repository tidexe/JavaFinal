# Progress Log

A running record of roadmap execution. `ROADMAP.md` holds the plan; this file records what
actually shipped, how it was verified, and where the next session should continue. Newest
entries go on top under **Log**.

## Status board

| Phase | Scope | Status | Completed |
| --- | --- | --- | --- |
| 0 | Setup (repo, scaffolds, MySQL, conventions) | Complete | 2026-12-08 |
| 1 | Database & core backend (catalogue, Flyway, errors) | Complete | 2026-12-08 |
| 2 | Auth & security (JWT, roles, audit) | Complete | 2026-12-08 |
| 3 | Circulation (borrow, return, renew, overdue, fines) | Complete | 2026-12-08 |
| 4 | Frontend (auth, catalogue, desk, reader portal, dashboard) | Complete | 2026-12-09 |
| 5 | Testing & quality (coverage, QA, performance) | Complete | 2026-12-18 |
| 6 | Deployment & documentation (Docker, final docs) | Not started | — |

## Log

### 2026-12-18 — Phase 5: test & quality baseline (complete)

**Shipped**

- **5.1 Self-contained backend tests:** integration base (`AbstractIntegrationTest`) starts a
  Testcontainers MySQL 8.0.45 container when Docker is present, or uses an existing server via
  `TEST_DB_URL` / `TEST_DB_USERNAME` / `TEST_DB_PASSWORD`. Each run wipes and re-migrates the test
  schema, and each test resets mutable tables to the seed rows.
- **5.2 Coverage gate:** JaCoCo report + `check-service-coverage` execution (≥ 70 % LINE coverage
  over `com.library.service.**`) runs on `verify`; surefire (unit) and failsafe (integration) are
  split by `*Test.java` / `*IT.java`. Current service-layer coverage is **97.7 %**
  (700 / 716 lines).
- **5.3 Security matrix:** `controller/SecurityMatrixTest.java` drives all documented endpoints ×
  {anonymous, READER, LIBRARIAN, ADMIN} through the real JWT filter chain and asserts 401/403/success
  statuses, the response envelope, validation → `40001`, malformed JSON, 415/406 media errors,
  tampered/expired tokens and disabled accounts.
- **5.4 Unit tests:** Mockito tests for `AuthServiceImpl`, `BookServiceImpl`,
  `CategoryServiceImpl`, `ReaderServiceImpl`, `ReportServiceImpl`, `FineServiceImpl`,
  `AuditServiceImpl`, `JwtService`, `LoginAttemptService`, `ClientIpResolver`, `SortResolver`
  and `GlobalExceptionHandler`.
- **5.5 Integration scenarios:** renew limit, return-with-fine (stock restore + fine row),
  disabled reader blocked from login/borrow/renew, category cycle + delete conflicts, book delete
  conflict, concurrent return vs. renew, and overdue scan racing a return.
- **5.6 Test isolation:** concurrency coverage lives in `BorrowConcurrencyIT` with per-test reset;
  the overdue scan now reads candidate ids and locks each record by id (`findByIdForUpdate`) so it
  serialises cleanly with returns instead of deadlocking on a secondary-index range.
- **5.7 Frontend test baseline:** Vitest + `@vue/test-utils` + jsdom configured
  (`frontend/vitest.config.js`, `src/test/mount.js`); 56 tests cover `utils/*`, `stores/user`,
  router guards, the Axios interceptor/error mapping, both form dialogs, `BorrowRecordsTable`,
  `LoadError`, category manager and `Not Found`. `npm test` script added.
- **5.8 Smoke test hardening:** `frontend/scripts/smoke-e2e.mjs` honours `E2E_BROWSER_PATH`
  (auto-detects installed browsers, legacy `E2E_BROWSER` alias kept), waits on API responses rather
  than table rows, and is idempotent via API preflight/teardown (unique stamps, cleanup of smoke
  books/categories, leftover loans on seed book 101, reader re-enable). Covers zh-CN locale +
  reload, reader register/login/profile/logout, librarian dashboard/catalogue/book+category CRUD,
  lend/renew/return with remark, overdue/fines pages, admin reader edit + disable, admin cleanup,
  and the reader portal. `e2e-failure.png` is ignored.
- **5.9 Error handling & states:** backend `GlobalExceptionHandler` returns JSON envelopes for 415
  (`41500`), 406 (`40600`) and 400 (`40001`) instead of 500; frontend `utils/errors.js` maps
  business codes to localized messages and preserves `code`/`status` on `RequestError`. Every list,
  the dashboard, book detail and category manager distinguish error from empty with `LoadError`
  retry affordances.
- **5.10 Authorization:** `GET /books?status=…` is LIBRARIAN/ADMIN-only via `@PreAuthorize`;
  when `status` is omitted readers are implicitly filtered to `status = 1`. `docs/API.md` §3.1
  documents the behavior.
- **5.11 Desk correctness:** circulation book picker now sends `status=1`; off-shelf/stock
  warnings added; `BorrowRecordsTable` renders `returnDate`, `remark` and error state; exposed
  `borrowDateFrom/To`, `readerId`, `bookId` filters and sort options; page resets on size/delete;
  `Not Found` route, `scrollBehavior` and `app.config.errorHandler` added. Category CRUD UI
  (`CategoryManagerDialog.vue`) added so the category APIs are reachable from the catalogue.
- **5.12 Contract & doc drift:** `docs/API.md` updated for per-endpoint sort defaults/allowed
  fields, `loanDays` 1–365, `available=false`, book `status` in create/update, category
  `clearParent`, reader keyword matching email, `activeBorrows` datetimes, field length limits,
  406/415 codes and report range cap. Code: `@Size` on `description`, `@Validated` bounds on
  `LibraryProperties`, `clearParent` handling, `available=false` filter.
- **5.13 Query plan review:** `V3__query_indexes.sql` adds `book.created_at`,
  `borrow_record.return_date` and `(status, due_date)`; `EXPLAIN` confirms index use for the
  catalogue sort, returns range, overdue scan and daily borrow trend. Report aggregation moved to
  SQL (`countBorrowsByDay`, `countReturnsByDay`, `topBorrowedBooks`), range capped at 366 days.
- **Security hardening started early:** `V2__real_seed_passwords.sql` moved to
  `db/dev` (loaded by `dev` profile only); `application.yml` no longer has a committed JWT secret
  default (prod fails fast without `JWT_SECRET`); dev fallback lives in `application-dev.yml`.

**Verification**

| Check | Command | Result |
| --- | --- | --- |
| Backend verify | `TEST_DB_URL=…:3308/library_test ./mvnw verify` | 60 unit/security + 10 integration tests, 0 failures; JaCoCo gate met (97.7 % service coverage) |
| Frontend tests | `cd frontend && npm test` | 13 files, 56 tests passed |
| Frontend lint | `cd frontend && npm run lint` | clean |
| Frontend build | `cd frontend && npm run build` | success (chunk-size warning only) |
| Browser E2E | `npm run smoke` against backend :8081 + Vite :5173 | all checks passed; no page or unexpected API errors |
| Dev migration | backend restart against `library_db` (MariaDB :3307) | `V3` applied (`flyway_schema_history` at v3) |

**Notes / deviations**

- The smoke run uses `E2E_BASE_URL=http://localhost:5173` in this environment because the local
  Vite dev server was already on 5173; the default remains 5174.
- Self-registered smoke readers cannot be deleted (no endpoint yet); they are disabled in the
  reader-management step, so repeated runs accumulate disabled reader rows but remain green.
- `BorrowConcurrencyIT` uses `TEST_DB_URL` against the local MySQL 8 test instance; on a clean
  machine without Docker, either start Docker or document a `TEST_DB_URL` target.

**Next — Phase 6**

1. Add multi-stage Dockerfiles for backend and frontend (nginx with `/api` proxy and SPA fallback)
   and a full `docker-compose.yml` with MySQL, healthchecks and pinned image tags.
2. Remove the `dev` profile default from the image; fail fast in `prod` without `JWT_SECRET`,
   `DB_PASSWORD` and explicit CORS origins; enable forwarding headers and readiness health.
3. Keep seed/password migrations dev-only, add `ddl-auto: validate` + schema drift check in CI,
   observability (`logback-spring.xml`, MDC request id, Actuator metrics), backup/restore runbook,
   GitHub Actions, and deployment/user documentation.

### 2026-12-18 — Internationalization (English + Simplified Chinese)

**Shipped**

- Added `vue-i18n` (Composition API mode) with locale bundles in `frontend/src/i18n/locales/`
  (`en.js`, `zh-CN.js`); locale detection defaults to the stored `library.locale` preference,
  then the browser language (`zh*` → `zh-CN`, otherwise `en`), with English fallback.
- Language switcher (`components/common/LocaleSwitch.vue`) on the login/register pages and in
  the staff/reader header; switching persists the choice, updates `<html lang>` and
  `document.title`, and syncs Element Plus locale (`el-config-provider`).
- Translated all UI copy, validation messages, confirm dialogs, toast messages, route titles,
  role/status labels and ECharts labels/tooltips; pluralized record/loan/fine/reader counts.
- Updated `frontend/scripts/smoke-e2e.mjs` to assert the localized status label (`Returned`).

**Verification**

| Check | Command | Result |
| --- | --- | --- |
| Frontend lint | `cd frontend && npm run lint` | clean |
| Frontend build | `cd frontend && npm run build` | success (chunk-size warning only) |
| Browser E2E (English) | `npm run smoke` against Vite + backend | all Phase 4 checks passed |
| Browser i18n check (zh-CN) | Playwright: auto-detect, switch + reload persistence, librarian/reader pages, Element Plus locale | passed; no missing i18n keys or warnings |

### 2026-12-09 — Phase 4: frontend implementation (complete)

**Shipped**

- Auth plumbing: `utils/request.js` (Axios instance, JWT header, envelope unwrapping, error
  toasts, 401/`40100` session reset), `utils/auth.js` (token/user storage), `stores/user.js`
  (Pinia session, `fetchMe`, role getters), login and reader self-registration pages.
- Shell and access control: role-based sidebar, user menu, route guards (`meta.roles`,
  redirect after login, staff/reader home routing), 403-safe navigation.
- Catalogue: paginated search (keyword, category tree, availability, shelf status, sort),
  cover thumbnails with fallback, book detail, create/edit dialog with validation, admin
  delete, librarian "Lend" shortcut.
- Circulation desk: reader lookup by name/card/phone/email, book lookup limited to available
  copies, loan creation with a configurable period, selected reader's active loans,
  return with optional remark and fine feedback, renew, and a filterable loan-record tab.
- Reader portal: my borrows (status filters, renew, quota header), my fines, profile card.
- Operations: readers directory with quota/status, edit dialog, admin enable/disable, active
  loan drawer; fines list; overdue-loans page with return action.
- Dashboard: range picker, six KPI cards, ECharts borrow/return trend, category doughnut,
  top-borrowed bars, empty states and loading skeletons.
- UX: loading overlays, empty tables, form validation, success/error toasts throughout.

**Backend gap-fill (needed by the UI, already in `docs/API.md`)**

- `GET /readers`, `GET /readers/{id}`, `PUT /readers/{id}`, `PUT /readers/{id}/status`
  (`ReaderController`, `ReaderService`, reader DTOs). Reader detail returns `activeBorrows`;
  disabling a reader also disables the linked `sys_user`.
- `GET /reports/summary` (`ReportController`, `ReportService`, report DTOs): totals, overdue
  count, unpaid fine sum, zero-filled daily trend, top 5 books, category distribution.
- Repository queries for the above; no schema change and no Flyway migration required.
- Dev CORS default now accepts Vite on `5173` **and** `5174` (Vite falls back when 5173 is
  occupied by another project). Override with `FRONTEND_ORIGIN` in production.

**Verification**

| Check | Command | Result |
| --- | --- | --- |
| Backend tests | `cd backend && .\mvnw.cmd test` | 13 tests, 0 failures (3 integration + 10 unit) |
| Frontend lint | `cd frontend && npm run lint` | clean |
| Frontend build | `cd frontend && npm run build` | success (ECharts chunk ~561 kB; warning only) |
| API smoke | login + books/readers/reports/borrows/my/fines with both roles | all `code: 0`; reader hitting `/readers` gets HTTP 403 |
| Browser E2E | `frontend/scripts/smoke-e2e.mjs` (Edge, headless) | librarian dashboard → catalogue → lend → return → readers → guard; reader catalogue → my borrows → profile |

The browser run used backend `:8081` and Vite `:5174`:

```powershell
cd frontend
$env:E2E_BASE_URL='http://localhost:5174'
npm run smoke
```

Screenshots (committed under `docs/screenshots/`): `phase4-dashboard.png`,
`phase4-circulation.png`, `phase4-book-detail.png`, `phase4-reader-portal.png`.

The smoke run creates one loan and returns it; the local `library_db` was reset afterwards
(`borrow_record` empty, book 101 stock back to 5/5) so the seed data is unchanged.

**Notes / deviations**

- Extra pages beyond the Phase 4 checklist (readers directory, fines list, overdue page) were
  added because the corresponding APIs already existed and the desk needs reader lookup.
- Reader self-registration UI was added alongside the login page; it was already in the API.
- Reader detail hides the active-loan table for non-staff; only staff can see member data.
- Dashboard top books are limited to 5; the trend is zero-filled per day for the selected
  range (default last 30 days).
- `playwright-core` is a dev dependency and drives an installed Edge/Chrome; no browser
  download is required.

**Next — Phase 5**

1. Add unit tests for `ReaderServiceImpl`, `ReportServiceImpl`, and `AuthServiceImpl`; current
   coverage is concentrated on borrow/return/renew.
2. Extend integration tests to renew limits, return-with-fine, and reader status blocking.
3. Run the browser smoke test as a manual QA checklist baseline; add checks for add/edit book
   dialogs and reader edit/disable.
4. `EXPLAIN` the catalogue and circulation list queries; confirm the new report aggregates are
   acceptable at seed scale (currently aggregated in Java over a bounded range).
