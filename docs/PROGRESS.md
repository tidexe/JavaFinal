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
| 5 | Testing & quality (coverage, QA, performance) | Not started — next | — |
| 6 | Deployment & documentation (Docker, final docs) | Not started | — |

## Log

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
