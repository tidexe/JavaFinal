# Library Management System — Project Roadmap

**Stack:** Java (Spring Boot) backend · Vue 3 frontend · MySQL database

**Document status:** Baseline plan, v1.0

---

## 1. Project Goals

Build a web-based library management system that supports the full circulation lifecycle of books
(catalogue → borrow → return → inventory) with role-based access for **readers** and **librarians**.

### Core capabilities

| Area | Capabilities |
| --- | --- |
| Catalogue | Book CRUD, categories, authors, ISBN, cover image, stock count, search & filter |
| Circulation | Borrow, return, renew, overdue detection, fine calculation |
| Members | Reader registration, profile, membership status, borrowing quota |
| Access control | JWT authentication, role-based authorization (READER / LIBRARIAN / ADMIN) |
| Reporting | Borrowing statistics, overdue list, popular books, inventory snapshot |

### Non-goals (v1)

- Online payment for fines
- E-book / full-text reading
- Multi-branch (single library location only)
- Native mobile applications

---

## 2. Technology Stack

### Backend

- **Java 17** (LTS)
- **Spring Boot 3.x**
  - Spring Web (REST API)
  - Spring Data JPA (or MyBatis-Plus if preferred)
  - Spring Security + JWT (stateless auth)
  - Spring Validation (request DTO validation)
  - Spring Boot Actuator (health & metrics)
- **MySQL 8.x** as the primary database
- **Redis** (optional, phase 4): token blacklist, cache for hot queries
- **Maven** for build, **Lombok**, **MapStruct** (DTO mapping)
- **Swagger / OpenAPI 3** (springdoc-openapi) for API documentation

### Frontend

- **Vue 3** (Composition API, `<script setup>`)
- **Vite** as build tool
- **Vue Router 4** (route guards by role)
- **Pinia** (state management: user session, permissions)
- **Element Plus** (UI component library)
- **Axios** (HTTP client with request/response interceptors)
- **ESLint + Prettier** (code style)

### DevOps & tooling

- Git (GitHub / GitLab), branch strategy: `main` / `develop` / `feature/*`
- Docker & Docker Compose (MySQL + backend + frontend + Nginx)
- Postman / Apifox for API testing
- JUnit 5 + Mockito for unit tests

---

## 3. Architecture

```
┌───────────────────────────┐        REST / JSON         ┌────────────────────────────┐
│  Vue 3 SPA (Vite, Pinia)  │ ─────────────────────────▶ │  Spring Boot REST API      │
│  Element Plus UI          │ ◀───────────────────────── │  Controller → Service →    │
│  Axios + JWT interceptor  │        Authorization: JWT  │  Repository → MySQL        │
└───────────────────────────┘                            └────────────────────────────┘
                                                                     │
                                                          ┌──────────▼──────────┐
                                                          │  MySQL 8 / Redis    │
                                                          └─────────────────────┘
```

### Backend layering

- `controller` — HTTP endpoints, parameter validation, no business logic
- `service` (+ `impl`) — business rules, transactions (`@Transactional`)
- `repository` — Spring Data JPA interfaces
- `entity` — JPA entities mapped to tables
- `dto` / `vo` — request and response models
- `config` — security, CORS, Jackson, OpenAPI configuration
- `common` — unified response wrapper, exceptions, error codes, utilities

### Frontend layout

```
src/
├── api/          # Axios modules per resource (book.js, borrow.js, auth.js)
├── assets/       # Static files, styles
├── components/   # Reusable components by domain (book/, borrow/, reader/)
├── layouts/      # Main layout
├── router/       # Routes + navigation guards
├── stores/       # Pinia stores (user)
├── utils/        # request.js (Axios instance), auth.js (token storage), helpers
└── views/        # Pages by domain: auth/, books/, circulation/, fines/,
                  # portal/ (reader pages), readers/, reports/
```

---

## 4. Database Design (initial)

### Tables

| Table | Purpose | Key columns |
| --- | --- | --- |
| `sys_user` | All accounts | `id`, `username`, `password_hash`, `role`, `status`, `created_at` |
| `reader` | Reader profile | `id`, `user_id`, `name`, `email`, `phone`, `card_no`, `max_borrow`, `status` |
| `book_category` | Categories | `id`, `name`, `code`, `parent_id` |
| `book` | Book catalogue | `id`, `isbn`, `title`, `author`, `publisher`, `publish_date`, `category_id`, `total_stock`, `available_stock`, `cover_url`, `location` |
| `borrow_record` | Circulation records | `id`, `reader_id`, `book_id`, `borrow_date`, `due_date`, `return_date`, `status`, `renew_count`, `fine_amount` |
| `fine` | Overdue fines | `id`, `borrow_id`, `amount`, `status`, `paid_at` |
| `operation_log` | Audit trail | `id`, `user_id`, `action`, `target`, `created_at` |

### Indexing & constraints

- Unique: `sys_user.username`, `book.isbn`, `reader.card_no`
- Index: `book(title)`, `book(author)`, `book(category_id)`, `borrow_record(reader_id, status)`, `borrow_record(book_id, status)`
- Foreign keys on `borrow_record.reader_id`, `borrow_record.book_id`, `book.category_id`
- Concurrency: borrow operation must lock the book row (`SELECT ... FOR UPDATE` or optimistic lock via `version`) to avoid negative stock

### ER outline

```
sys_user 1──1 reader 1──* borrow_record *──1 book *──1 book_category
                              │
                              └──0..1 fine
```

---

## 5. API Design (conventions)

- Base path: `/api/v1`
- JSON request/response, UTF-8, timestamps in ISO-8601
- Unified response envelope:

```json
{ "code": 0, "message": "OK", "data": { } }
```

- Pagination: `?page=1&size=10&sort=createdAt,desc` → response contains `content`, `totalElements`, `totalPages`
- Errors: HTTP status + business code (`40001` invalid parameter, `40100` unauthorized, `40300` forbidden, `40400` not found, `40900` conflict, `50000` internal error)

### Main endpoints

| Method | Path | Role | Description |
| --- | --- | --- | --- |
| POST | `/auth/login` | public | Login, returns JWT |
| POST | `/auth/register` | public | Reader self-registration |
| GET | `/auth/me` | any | Current user profile |
| GET | `/books` | any | Paginated search (keyword, category, availability) |
| GET | `/books/{id}` | any | Book detail |
| POST | `/books` | LIBRARIAN | Create book |
| PUT | `/books/{id}` | LIBRARIAN | Update book |
| DELETE | `/books/{id}` | ADMIN | Delete book |
| POST | `/borrows` | LIBRARIAN | Borrow a book for a reader |
| PUT | `/borrows/{id}/return` | LIBRARIAN | Return a book |
| PUT | `/borrows/{id}/renew` | READER | Renew (limit by `renew_count`) |
| GET | `/borrows/my` | READER | Current reader's records |
| GET | `/borrows/overdue` | LIBRARIAN | Overdue list |
| GET | `/readers` | LIBRARIAN | Reader list / search |
| PUT | `/readers/{id}/status` | ADMIN | Enable / disable reader |
| GET | `/reports/summary` | LIBRARIAN | Dashboard statistics |

---

## 6. Milestones & Timeline

Estimated total: **8 weeks** (adjustable to team size; assume 1–2 developers).

### Phase 0 — Setup (Week 1)

- [x] Initialize Git repository, branch strategy, `.gitignore`, README
- [x] Scaffold Spring Boot project (Maven, dependencies, profiles `dev`/`prod`)
- [x] Scaffold Vue 3 + Vite project, ESLint/Prettier, Element Plus
- [x] Provision MySQL 8 locally and via Docker Compose
- [x] Define code style, commit message convention, PR template

**Exit criteria:** both projects start locally; `/actuator/health` returns `UP`; frontend renders a blank layout page.

### Phase 1 — Database & Core Backend (Weeks 2–3)

- [x] Write DDL scripts and Flyway/Liquibase migrations
- [x] Entities, repositories, DTOs
- [x] Unified response wrapper, global exception handler, error codes
- [x] Book & category CRUD services and controllers
- [x] Pagination, sorting, keyword search, validation
- [x] OpenAPI documentation enabled

**Exit criteria:** all book endpoints pass Postman tests; API docs reachable at `/swagger-ui.html`.

### Phase 2 — Auth & Security (Week 3–4)

- [x] Password hashing (BCrypt), login/registration
- [x] JWT issuance, filter, role-based method security
- [x] CORS configuration, rate limiting on login
- [x] Audit logging of sensitive operations

**Exit criteria:** protected endpoints reject unauthenticated requests with `401`; role checks return `403` correctly.

### Phase 3 — Circulation Logic (Weeks 4–5)

- [x] Borrow flow with stock locking and quota check
- [x] Return flow with stock restore
- [x] Renew rules (max renewals, not allowed when overdue or reserved)
- [x] Overdue detection scheduled job (daily) + fine calculation
- [x] Transactional consistency tests for concurrent borrow

**Exit criteria:** concurrent borrow tests never produce negative `available_stock`; overdue job flags records correctly.

### Phase 4 — Frontend Implementation (Weeks 5–7)

- [x] Login page, token storage, Axios interceptors (auto-attach token, 401 redirect)
- [x] Layout with role-based menu, route guards
- [x] Book list with search/filter/pagination, book detail, add/edit dialogs
- [x] Borrow/return workstation page for librarians
- [x] Reader portal: my borrows, renew, profile
- [x] Dashboard with statistics (ECharts)
- [x] Loading states, empty states, form validation, error toasts

**Exit criteria:** full user journey works end-to-end in the browser for both roles.

**Status:** complete — verified with a two-role Playwright smoke test on 2026-12-09; see
`docs/PROGRESS.md`.

### Phase 5 — Testing & Quality (Week 7)

- [ ] Unit tests for services (JUnit 5 + Mockito), target ≥ 70% service coverage
- [ ] Integration tests for critical flows (borrow, return)
- [ ] Frontend smoke test of key pages; manual QA checklist
- [ ] Bug triage and fixes; performance check on list queries (EXPLAIN)

**Exit criteria:** test suite green; no critical/high open bugs.

### Phase 6 — Deployment & Documentation (Week 8)

- [ ] Dockerize backend and frontend (Nginx serving static build, reverse proxy `/api`)
- [ ] `docker-compose.yml` for MySQL + Redis + backend + frontend
- [ ] Environment variables for DB credentials, JWT secret
- [ ] Database backup script, logging configuration, monitoring basics
- [ ] Final docs: README, API reference, deployment guide, user manual

**Exit criteria:** one-command startup (`docker compose up -d`) yields a working system.

---

## 7. Risks & Mitigations

| Risk | Impact | Mitigation |
| --- | --- | --- |
| Concurrent borrow causing negative stock | High | Row-level lock / optimistic locking + transactional tests |
| Overdue/fine rules unclear | Medium | Confirm rules with stakeholders before Phase 3 |
| Scope creep (reservations, notifications) | Medium | Keep non-goals list; log new requests for v2 |
| Frontend/backend API drift | Medium | OpenAPI as contract; generate/update docs in each PR |
| Data loss in production | High | Automated daily MySQL dump + restore drill |
| Weak password/JWT handling | High | BCrypt, short-lived access token, secret via env var |

---

## 8. Definition of Done (v1.0)

1. All milestone exit criteria met.
2. End-to-end demo: librarian adds books → reader borrows → renews → returns → overdue fine computed.
3. Role separation verified (reader cannot access librarian endpoints).
4. Test suite passes; no critical bugs.
5. Documentation complete; deployment reproducible from a clean machine.

---

## 9. Future Roadmap (v2 candidates)

> **Superseded:** the forward plan now lives in [`ROADMAP_V2.md`](ROADMAP_V2.md) (Phases 5–12,
> derived from a code audit on 2026-12-18). The list below is the original v1 brainstorm.

- Book reservation and waiting queue
- Email / SMS due-date and overdue notifications
- Fine payment integration
- Multi-branch inventory and inter-branch transfer
- Barcode / RFID scanning at the circulation desk
- Data export (Excel / PDF) for reports
- Fine-grained permission management UI
