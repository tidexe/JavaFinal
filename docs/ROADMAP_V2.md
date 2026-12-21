# Library Management System — Roadmap v2.0

**Baseline:** v1.0 Phases 0–4 of [`ROADMAP.md`](ROADMAP.md) shipped (2026-12-09); the English/中文 UI
layer shipped 2026-12-18. `ROADMAP.md` stays the historical v1 plan; **this document is the forward
plan.**

**Method:** every item below was derived from a file-level audit of `backend/` and `frontend/` on
2026-12-18. Items cite the code that motivates them (`path` + symbol); items without a citation are
product judgements, not defects.

**Sizing:** `S` ≈ ≤ 2 days · `M` ≈ ≤ 1 week · `L` ≈ 2–4 weeks, for 1–2 developers.

---

## 1. Where we stand

What v1 got right and should not be re-litigated: row-locked borrow/return
(`BookRepository.findByIdForUpdate`), reader-scoped endpoints derived from the JWT, one response
envelope, Flyway-managed schema, role guards on both sides, complete i18n key parity (334 keys, no
missing or unresolved `t()` calls).

Five structural gaps remain:

| # | Gap | Evidence | Phase |
| --- | --- | --- | --- |
| 1 | **v1 is unfinished where it matters**: 13 backend tests and no frontend tests, no CI, no Dockerfile for either app, no backup, no logging/metrics config, no deployment or user docs | `backend/src/test` (2 classes), `frontend/package.json` (no `test` script), `docker-compose.yml` (MySQL only), no `.github/` | 5, 6 |
| 2 | **Operational correctness has known holes**: fines can never be settled and the nightly job would corrupt them once they can; the overdue scan locks every overdue row in one transaction, is not restart-safe and has no catch-up; audit rows commit even when the business transaction rolls back; return silently clamps stock; business timestamps mix a hard-coded `Asia/Shanghai` with JVM-default `@CreationTimestamp` | `BorrowServiceImpl.upsertFine` / `markOverdue` / `returnBook`, `BorrowRecordRepository.findByStatusAndDueDateBefore`, `AuditService` (`REQUIRES_NEW`), `AuthServiceImpl` / `ReportServiceImpl` vs entity timestamps | 8 |
| 3 | **Identity is thin**: no password change, no staff/user management, no logout or token revocation, in-memory login limiter that `X-Forwarded-For` defeats, unlimited self-registration, seed accounts with a published password in every environment, prod silently falls back to the committed JWT secret | `AuthController`, `JwtService`, `LoginAttemptService`, `ClientIpResolver`, `AuthServiceImpl.register`, `V2__real_seed_passwords.sql`, `application.yml` (`app.jwt.secret`, `spring.profiles.active`) | 6.2, 6.3, 7 |
| 4 | **The domain model is title-level only**: `book` is two integer counters and one free-text `location` — no copies, holds, notifications, lost/damaged workflow, stocktake, import/export or barcode | `book` table, `BorrowServiceImpl`, no `reservation`/`book_copy`/`notification` tables | 9, 10 |
| 5 | **Discovery and insight are shallow**: `lower(col) like '%…%'` cannot use any index; reports aggregate in Java over an unbounded date range; the dashboard shows an endless skeleton on failure; every list renders a failed request as "no results"; several supported filters are never sent by the UI | `BookServiceImpl.buildSpecification`, `ReaderServiceImpl`, `ReportServiceImpl.summary`/`buildTrend`, `DashboardView.vue`, `BookListView.vue` / `ReaderListView.vue` / `FineListView.vue` / `OverdueView.vue` loaders, `CirculationView.vue` | 5.9–5.12, 11 |

---

## 2. Principles for v2

1. **Contract first.** Every change updates `docs/API.md` (paths, roles, payloads, codes) and, for
   schema changes, adds a Flyway migration and updates `docs/DB_SCHEMA.sql`. No feature without docs.
2. **Fail loudly.** Never clamp, guess or silently swallow (stock restore, audit failures, overdue
   scan errors). An error the operator can see beats a wrong number that looks fine.
3. **Every capability ships with tests, audit, i18n strings and a rollback note.**
4. **Boring infrastructure.** No new datastore unless a phase justifies it — Redis only when Phase 7
   (shared rate limiting / revocation) or Phase 11 (cache) needs it.
5. **Reader scope stays token-derived.** `/borrows/my`, `/borrows/{id}/renew`, `/fines/my` and any
   new self-service endpoint take the reader from the JWT, never a parameter.

---

## 3. Phase map

| Phase | Theme | Size | Depends on | Unlocks |
| --- | --- | --- | --- | --- |
| **5** | Test & quality baseline (close v1) | 2 weeks | — | safe refactoring for everything below |
| **6** | Production readiness (deploy & operate) | 2 weeks | 5 | a real deployment, CI, backups, observability |
| **7** | Security & identity | 2–3 weeks | 6 | staff accounts, revocation, safe public registration |
| **8** | Circulation correctness, fines & audit | 2–3 weeks | 5 | trustworthy money, stock and audit data |
| **9** | Copies & inventory (structural) | 3–4 weeks | 8 | lost/damaged, stocktake, barcode, per-copy holds |
| **10** | Holds, notifications & reader self-service | 3 weeks | 7, 9 | reader-facing value |
| **11** | Search, reporting & performance | 2–3 weeks | 5 | scale and insight |
| **12** | Scale & ecosystem (stretch) | open | 9–11 | multi-branch, SSO, integrations |

Phases 7 and 8 can run in parallel after 5. Phase 11 can start any time after 5. **Phase 9 is the
critical path** for 10: reservations on counters alone would have to be rewritten once copies exist.

---

## 4. Phase 5 — Test & quality baseline (close v1)

**Goal:** make the existing system safe to change, and fix the client-facing defects the audit found.

- [x] **5.1 Self-contained backend test run** `M` — add Testcontainers (MySQL 8) or a documented
  `docker compose` test profile so `./mvnw test` works on a clean machine. Today
  `src/test/resources/application-test.yml` needs a hand-provisioned `library_test` schema.
- [x] **5.2 Coverage you can see** `S` — JaCoCo plugin, report and a service-layer gate (≥ 70 %, the
  v1 target that is currently unmeasurable); split surefire (unit) / failsafe (integration).
- [x] **5.3 Security matrix tests** `M` — `@WebMvcTest` / MockMvc for all 25 endpoints ×
  {anonymous, READER, LIBRARIAN, ADMIN}: 401/403/200, envelope shape, validation → `40001`,
  tampered/expired token. `spring-security-test` is already a dependency and is never used.
- [x] **5.4 Unit tests for untested services** `M` — `AuthServiceImpl`, `BookServiceImpl`,
  `CategoryServiceImpl`, `ReaderServiceImpl`, `ReportServiceImpl`, `FineServiceImpl`, `JwtService`,
  `LoginAttemptService`, `ClientIpResolver`, `SortResolver`, `GlobalExceptionHandler`.
- [x] **5.5 Integration scenarios** `M` — renew limit, return-with-fine, disabled reader blocked from
  borrow / login / renew, category cycle and delete conflict, book delete conflict, concurrent
  return and renew, overdue scan racing a return.
- [x] **5.6 Test isolation** `S` — `BorrowConcurrencyTest` calls `markOverdue()` against the whole
  shared schema and cleans up with hand-written JDBC; move to per-test transactions or schema.
- [x] **5.7 Frontend test baseline** `M` — Vitest + `@vue/test-utils` + jsdom for `utils/*`,
  `stores/user.js`, the Axios interceptor, router guards and both form dialogs; add `npm test`.
- [x] **5.8 Smoke test hardening** `M` — wait on API responses instead of `.el-table__row`
  (race in `smoke-e2e.mjs`), honour the documented `E2E_BROWSER_PATH` (script reads `E2E_BROWSER`,
  defaults to a Windows Edge path), cover register / book CRUD / category / overdue / fines / renew /
  reader edit+disable / logout / zh-CN, add seed+teardown so the run is idempotent, ignore
  `e2e-failure.png`.
- [x] **5.9 Error handling & states** `M` —
  - backend: handle `HttpMediaTypeNotSupportedException` (415), `HttpMediaTypeNotAcceptableException`
    (406) and `MissingServletRequestParameterException` (400) in `GlobalExceptionHandler`; they
    currently surface as `50000`.
  - frontend: distinguish *error* from *empty* in every list (retry affordance) instead of blanking
    the table and relying on a 3-second toast; give the dashboard a real error state instead of an
    endless skeleton; keep the rejected `code`/HTTP status so views can map errors to fields; add a
    business-code → localized message map (server messages are English-only today).
- [x] **5.10 Enforce documented authorization** `S` — `GET /books` accepts `status` and returns
  off-shelf titles to readers, although `docs/API.md` §3.1 marks it LIBRARIAN/ADMIN-only
  (`BookController.search` has no `@PreAuthorize`; only the UI hides it). Decide and enforce.
- [x] **5.11 Desk correctness** `S` — the circulation book picker searches with `available: true`
  but no `status: 1`, so off-shelf books can be selected and then silently blocked
  (`CirculationView.vue`); show an explicit off-shelf/off-stock warning; show `returnDate` and
  `remark` in `BorrowRecordsTable.vue` (staff type a remark that is never rendered); expose the
  unused `borrowDateFrom/To`, `readerId`, `bookId` filters and sorting; reset the page when page
  size or a delete changes the result set; add a Not Found route, `scrollBehavior` and
  `app.config.errorHandler`.
- [x] **5.12 Contract & doc drift sweep** `S` — sort defaults (`createdAt,desc` documented vs
  `borrowDate,desc` / `dueDate,asc` in code), `loanDays` bounds (1–365), reader keyword also matching
  email, `activeBorrows` returning datetimes not dates, `status` in book create/update bodies,
  `available=false` behaviour, category `parentId` cannot be cleared, `@Size` on `description`.
- [x] **5.13 Query plan review** `M` — `EXPLAIN` catalogue, circulation and report queries; add
  `book.created_at` (the default sort has no index), `borrow_record.return_date` and
  `(status, due_date)`; cap the report range (`ReportServiceImpl.buildTrend` allocates one bucket per
  day for any range); move report aggregation into SQL.

**Exit criteria:** `./mvnw test` and `npm test` are green from a clean clone; the coverage gate is
enforced; every endpoint has a role-matrix test; no client error returns 500; `docs/API.md` matches
the code.

---

## 5. Phase 6 — Production readiness (deploy & operate)

**Goal:** one command to a working system, and the ability to operate it.

- [ ] **6.1 Containerize** `M` — backend multi-stage Dockerfile (non-root, layered jar), frontend
  build → nginx (`/api` proxy, SPA fallback, gzip, security headers), `.dockerignore`; full
  `docker-compose.yml` with mysql + backend + frontend, healthchecks, `depends_on: service_healthy`,
  pinned image tags, MySQL port not published by default, root password kept out of the healthcheck
  command line.
- [ ] **6.2 Fail-fast configuration** `S` — no `dev` profile default in the image
  (`spring.profiles.active: ${SPRING_PROFILES_ACTIVE:dev}`); prod must not fall back to the committed
  `JWT_SECRET`, `DB_PASSWORD` or localhost CORS origins — validate at startup; set
  `server.forward-headers-strategy` and an explicit port; expose a `/actuator/health` readiness group.
- [ ] **6.3 Migrations & seed data** `M` — keep seed rows and the dev password out of prod (separate
  Flyway location enabled in `dev` only); `V2__real_seed_passwords.sql` is an unconditional `UPDATE`
  that resets `admin` / `librarian01` / `reader2026` to the published password on any baselined
  database — neutralise it for non-dev; no `baseline-on-migrate` in prod; never mount
  `docs/DB_SCHEMA.sql` (it `DROP TABLE`s everything) as an init script; add `ddl-auto: validate` to
  CI and an automated drift check between `docs/DB_SCHEMA.sql` and the migrations.
- [ ] **6.4 Observability** `M` — `logback-spring.xml` (JSON in prod, rotation), MDC request id and
  access log, Actuator `metrics` + `prometheus`, custom metrics (overdue job runs/failures, login
  failures, 429s), build info, alert rules for job failure and error rate.
- [ ] **6.5 Backup & recovery** `M` — scheduled `mysqldump`/XtraBackup with retention, a documented
  and rehearsed restore drill (including `flyway_schema_history`), runbook entry.
- [ ] **6.6 CI/CD** `M` — GitHub Actions: backend test + coverage, frontend lint + test + build,
  Docker build, dependency scanning (Dependabot), branch protection, changelog.
- [ ] **6.7 Documentation** `M` — deployment guide, ops runbook (backup/restore, rotate JWT, stuck
  overdue job, seed reset), staff and reader user manual, README refresh.

**Exit criteria:** `docker compose up -d` yields a working system on a clean machine; the restore
drill passes; CI is green on every PR; no dev default, seed account or committed secret is reachable
in a prod-profile start.

---

## 6. Phase 7 — Security & identity

**Goal:** accounts that can be managed and revoked, and a public surface that can be abused safely.

- [ ] **7.1 Account lifecycle** `M` — `PUT /auth/password` (self), admin password reset, ADMIN user
  management (`/users`: create LIBRARIAN/ADMIN, change role, enable/disable). `docs/API.md` §1.5
  already promises ADMIN "user management"; nothing implements it. Force a password change for seeded
  accounts on first login.
- [ ] **7.2 Sessions** `M` — refresh token with rotation, logout with revocation (`jti` blacklist in
  DB or Redis), shorter access token, invalidation on password/role/status change. Decide token
  storage: httpOnly cookie + CSRF, or `localStorage` + a strict CSP (today the token sits in
  `localStorage`, `frontend/src/utils/auth.js`).
- [ ] **7.3 Authentication hardening** `M` — constant-time-ish login (dummy BCrypt for unknown users),
  no "account disabled" oracle, generic registration-conflict message, password policy and
  breached-password check, email verification, registration rate limit or approval
  (`AuthServiceImpl.register` accepts `clientIp` and never uses it; registration is unlimited and
  immediately grants `maxBorrow = 5`).
- [ ] **7.4 Rate limiting** `M` — replace `LoginAttemptService` (unbounded in-memory map keyed by
  `username|ip`, lost on restart, not shared across replicas, trivially defeated by a random
  `X-Forwarded-For`) with a bounded shared limiter (Redis / Bucket4j) keyed per IP **and** per
  account; audit 429s.
- [ ] **7.5 Trusted proxy** `S` — `ClientIpResolver` trusts the first `X-Forwarded-For` hop
  unconditionally, so audit IPs and rate-limit keys are attacker-controlled; configure trusted
  proxies.
- [ ] **7.6 Exposure** `S` — gate Swagger UI / `/v3/api-docs` and Actuator health details by profile
  and role; security headers; request size limits; remove the demo-credentials box from the
  production login page (`LoginView.vue`).
- [ ] **7.7 Data protection** `M` — mask phone/email in logs and audit payloads, PII retention and
  reader anonymisation on deletion, "export my data".
- [ ] **7.8 Authorization sweep** `S` — `@Positive`/`@Min` on ids, ownership checks on new
  endpoints, mass-assignment review, cache the per-request user lookup in
  `JwtAuthenticationFilter` with invalidation on status/role change.

**Exit criteria:** a threat-model checklist is signed off; revocation and password rotation work end
to end; registration abuse is contained; security regression tests run in CI; an independent review
finds no P0 item.

---

## 7. Phase 8 — Circulation correctness, fines & audit

**Goal:** money, stock and audit data that can be trusted and reconciled.

- [ ] **8.1 Fine lifecycle** `L` — pay / waive endpoints (LIBRARIAN/ADMIN), payment records (partial
  payments, method, receipt), fine cap and grace period, block borrow/renew above an unpaid
  threshold, **preserve `status` in `BorrowServiceImpl.upsertFine`** (today the nightly refresh
  re-inflates the amount of a PAID/WAIVED fine), `GET /borrows/{id}`, enriched `FineResponse` (reader,
  book, dates, overdue days — a fine currently shows only `borrowId`, so neither role can tell what
  it is for), expose the fine rate to the UI.
- [ ] **8.2 Overdue job redesign** `M` — batched/paginated processing with ordered locking (today a
  single `FOR UPDATE` over every overdue row plus 2 queries per record), idempotent, catch-up after
  downtime (last-run marker or startup run), manual trigger for ADMIN, distributed lock (ShedLock)
  for multi-instance, metrics and alerting, job-run history, audit only on success.
- [ ] **8.3 Audit trail** `M` — write after commit (or via an outbox/queue) instead of
  `REQUIRES_NEW`: audit rows currently survive rolled-back operations, double the JDBC connections
  per audited request, can stall on uncommitted FK locks and are swallowed as a `WARN` when they
  fail. Add `GET /audit-logs` (ADMIN) with filters and a UI viewer, retention policy, and before/after
  values for stock changes.
- [ ] **8.4 Stock integrity** `M` — `returnBook` must fail loudly instead of clamping to
  `total_stock`; add a reconciliation job (`total − available` vs active loans); stock-history table;
  require a reason for `totalStock` edits (any LIBRARIAN can change it silently today).
- [ ] **8.5 Circulation rules** `M` — no duplicate active loan of the same title per reader; disabled
  reader cannot renew (currently only `borrow` checks status); reader card expiry; per-reader-type
  loan days / quota / fine rate; renew blocked when a hold exists (after Phase 10); document
  due-date semantics (datetime vs date, day-granularity overdue) and the grace period.
- [ ] **8.6 One clock** `S` — inject a `Clock`, set `hibernate.jdbc.time_zone`, stop mixing hard-coded
  `Asia/Shanghai` with JVM-default `@CreationTimestamp` / `lastLoginAt`; fixed-clock tests.
- [ ] **8.7 Catalogue lifecycle** `S` — archive/soft delete instead of "never delete once borrowed"
  (`BookServiceImpl.delete` rejects any historical loan); allow clearing a category's parent;
  cycle-safe tree rendering.

**Exit criteria:** fines can be settled and reconciled end to end; the overdue job is restart-safe,
serialised and observable; the audit trail is queryable and truthful; stock drift is detected, not
hidden.

---

## 8. Phase 9 — Copies & inventory (structural)

**Why first among features:** it is the one change that unlocks lost/damaged handling, stocktake,
barcode, per-copy holds and multi-branch. Everything else in Phases 10–12 builds on it.

- [ ] **9.1 `book_copy` model + migration** `L` — copy id, barcode, `book_id`, branch/shelf,
  condition, status (AVAILABLE / BORROWED / ON_HOLD / LOST / DAMAGED / REPAIR / ARCHIVED), acquired
  date and price; generate copies from `total_stock`; keep the counters as cached values reconciled
  by 8.4.
- [ ] **9.2 Copy-level circulation** `L` — `borrow_record.copy_id`, lock the copy row, desk picks or
  auto-assigns a copy, return by barcode; keep `bookId`-only borrow working (auto-assign) for API
  compatibility.
- [ ] **9.3 Lost & damaged** `M` — return with condition, replacement fee as a fine type, write-off,
  stock adjustment with audit.
- [ ] **9.4 Stocktake** `M` — inventory session, scan/compare, discrepancy report, adjustment with
  reason and audit.
- [ ] **9.5 Catalogue depth** `L` — ISBN/barcode lookup endpoints (the desk currently full-text
  searches; `ReaderRepository.findByCardNo` exists and is unused), metadata import (Open Library /
  Google Books or CSV), cover upload with storage, thumbnails and a configurable base URL (relative
  `/covers/...` 404s behind the Vite proxy, and seed data has no covers at all), tags / series /
  edition / language / pages / price, batch import and export with a validation report.
- [ ] **9.6 Barcode at the desk** `M` — label generation and printing, scanner input (keyboard wedge
  and camera), quick return.

**Exit criteria:** every physical copy is individually traceable; stock numbers are derived and
reconcilable; lost and damaged books have a workflow; the catalogue can be imported and exported in
bulk.

---

## 9. Phase 10 — Holds, notifications & reader self-service

- [ ] **10.1 Reservations** `L` — `reservation` table, queue position, place/cancel, hold expiry, a
  hold reserves a copy, auto-assign on return, renew blocked when a hold exists (the v1 roadmap
  already promised this rule), staff hold-queue view.
- [ ] **10.2 Notifications** `L` — in-app notification centre plus email (`spring-boot-starter-mail`)
  and an optional SMS webhook; templates for due-soon, overdue, hold-ready, fine issued, account
  disabled; notification log with retry; preferences and quiet hours; a sender with the same
  robustness as 8.2.
- [ ] **10.3 Reader self-service** `M` — edit own profile (`PUT /readers/{id}` is LIBRARIAN-only
  today), change password, reading history with filters, quota/hold/fine summary, optional borrow
  request or self-checkout, downloadable receipts.
- [ ] **10.4 Reader types** `M` — student / teacher / public tiers (quota, loan days, fine rate,
  expiry), bulk reader import, card printing. Staff currently cannot create a reader at the desk;
  readers can only self-register.

**Exit criteria:** a reader can reserve, be notified and manage their own account without staff
intervention; staff can work the hold queue.

---

## 10. Phase 11 — Search, reporting & performance

- [ ] **11.1 Search** `L` — MySQL FULLTEXT with the `ngram` parser (Chinese) or OpenSearch if scale
  demands; relevance ranking, facets (category, availability, language, year), advanced syntax,
  autocomplete, exact ISBN/barcode lookup. `lower(col) like '%…%'` cannot use `idx_book_title`,
  `idx_book_author`, `idx_reader_name` or `idx_reader_phone`.
- [ ] **11.2 Reporting** `L` — SQL-side aggregation with range caps, new reports (circulation by
  category and reader, overdue ageing, fine collection, inventory turnover, zero-circulation titles),
  CSV/XLSX/PDF export, scheduled report mail, dashboard drill-down and caching, accessible data
  tables behind the charts.
- [ ] **11.3 Performance** `M` — Redis cache for hot catalogue and report paths with invalidation,
  pagination count optimisation, batch writes, connection-pool tuning, async report generation, a
  load test (k6 / JMeter) with p95 targets.

**Exit criteria:** search returns relevant results for Chinese and English queries at realistic
scale; dashboard and reports meet their response targets.

---

## 11. Phase 12 — Scale & ecosystem (stretch)

Multi-branch inventory with inter-branch transfer · inter-library loan · SSO (OIDC / campus LDAP) ·
public OPAC API with keys and webhooks · PWA and mobile layout · WCAG AA, dark mode, reduced motion ·
e-resources · reading recommendations · MARC import.

---

## 12. Immediate actions (this week)

| Action | Why |
| --- | --- |
| Commit the i18n work | `frontend/src/i18n/`, `frontend/src/components/common/` and 20+ modified files are untracked/modified — the 2026-12-18 delivery exists only in the working tree |
| Neutralise `V2__real_seed_passwords.sql` and the committed JWT secret default | Any baselined database gets `admin` reset to a published password; a prod start without `JWT_SECRET` is forgeable |
| Fix the smoke script env var (`E2E_BROWSER_PATH`) and the `.el-table__row` race | The documented command fails on Linux/macOS and the catalogue assertion can pass against stale rows |
| Add the 415/406/400 handlers and the `GET /books?status` role gate | Client errors return 500; readers can enumerate off-shelf titles |

---

## 13. Quick wins (≤ 2 days each)

| Item | Evidence |
| --- | --- |
| `GET /books/isbn/{isbn}` and reader lookup by card number | `ReaderRepository.findByCardNo` exists and is never called |
| `GET /borrows/{id}` plus reader/book fields in `FineResponse` | `FineResponse` exposes only `borrowId`; fines screens are not actionable |
| Password change endpoint | No way to rotate a compromised password |
| Category CRUD UI | `frontend/src/api/category.js` exports create/update/delete that nothing imports; the tree is frozen at seed data |
| Indexes: `book.created_at`, `borrow_record.return_date`, `(status, due_date)` | Default catalogue sort and the overdue/return queries have no supporting index |
| Cap the report date range and move aggregation into SQL | `ReportServiceImpl.buildTrend` / `buildTopBooks` / `buildCategoryDistribution` |
| Validate `LibraryProperties` (`@Validated`) | Negative `fine-per-day` or `loan-days: 0` start happily |
| `@Size` on `description`, `@Positive` on ids, `keyword` length cap | Over-long values surface as a misleading `40900` |
| Delete dead code | `LibraryProperties.overdueCron`, `BusinessException(ErrorCode)`, `existsByCardNo`, unused imports, manual `PageResponse` construction |
| Expose circulation rules to the UI | `loanDays = ref(30)` and `:max-renew="2"` are hard-coded in the views and will drift from `library.*` |
| Annotate OpenAPI (`@SecurityRequirement`, `@Schema`) | The `bearerAuth` scheme is registered but never applied, so "Try it out" sends no token |
| Frontend: `.env.development` / `.env.production`, preview proxy, `manualChunks`, per-component Element Plus imports | `baseURL` and the proxy target are hard-coded; `index-*.js` is ~1.19 MB plus a ~562 kB dashboard chunk |
| Ignore `e2e-failure.png`; pin `mysql:8.0` to a patch tag | Failed smoke runs leave untracked artifacts; image drift between environments |

---

## 14. Icebox / explicit non-goals

- Full-text e-book reading and a reader app (v1 non-goals; still out of scope).
- Online payment gateway — record offline payments first (8.1); integrate a gateway only if the
  library actually collects online.
- Multi-tenant SaaS.
- Elasticsearch/OpenSearch before MySQL FULLTEXT has been tried and measured.

---

## 15. Risks

| Risk | Impact | Mitigation |
| --- | --- | --- |
| `book_copy` migration touches the hot borrow/return path | High | Ship behind the existing row locks; keep `bookId`-only borrow working; reconcile counters daily; run the concurrency tests against copies before cutover |
| Scope creep across Phases 9–11 | High | Each phase has exit criteria; anything not in a phase goes to the icebox |
| Notification deliverability (mail reputation, SMS cost) | Medium | In-app first, email second, SMS last; log every send with retry |
| Redis becomes a new operational dependency | Medium | Introduce it only for rate limiting/revocation (7.2/7.4) and caching (11.3); keep a no-Redis fallback for local dev |
| Fixing the audit pattern changes transaction behaviour | Medium | Add regression tests first (5.5); migrate callers one by one |
| Security work is invisible in demos | Medium | Tie each item to a concrete abuse case and a test |

---

## 16. Definition of done (v2.0)

1. Phases 5–8 exit criteria met; CI green; coverage gate enforced.
2. A copy can be traced from acquisition to loan to return, loss or write-off.
3. Fines can be issued, paid, waived and reconciled; the overdue job is restart-safe.
4. Reservations and notifications work end to end for a reader without staff intervention.
5. Staff accounts are managed, sessions revocable, and no dev default or seed credential is reachable
   in a prod-profile start.
6. `docs/API.md`, `docs/DB_SCHEMA.sql`, `docs/PROGRESS.md` and this roadmap agree with the code.

---

## 17. Working rules

- Update `docs/API.md` and `docs/DB_SCHEMA.sql` in the same change as the code; add a Flyway
  migration for every schema change.
- Append a `docs/PROGRESS.md` entry when a phase completes, with the verification commands and
  results.
- New UI copy goes into both locale bundles; new error messages get a business-code mapping.
- New sensitive operations are audited and role-checked; new reader-scoped endpoints derive the
  reader from the JWT.
- No secrets, seed passwords or dev defaults in the repository.
