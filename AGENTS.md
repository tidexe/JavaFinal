# AGENTS.md

Repository status: Phases 0–3 of `docs/ROADMAP.md` are implemented. `backend/` is a
working Spring Boot API; `frontend/` is a Vue 3 + Vite scaffold (Phase 4 UI not built).
`docs/` remains the source of truth.

## Sources of truth

- `docs/API.md` — REST contract: paths, roles, payloads, status/error codes. Most specific source for API behavior.
- `docs/DB_SCHEMA.sql` — reference MySQL 8 DDL, seed data, queries. Most specific source for tables, columns, constraints, indexes.
- `docs/ROADMAP.md` — stack, layering, milestones and progress checkboxes.
- When changing a feature, keep all three aligned; a schema change normally needs a matching API example and a Flyway migration.

## Stack

Java 17 + Spring Boot 3 (Web, Spring Data JPA, Spring Security/JWT, Validation,
Actuator), MySQL 8, Maven Wrapper, Lombok, springdoc-openapi. Frontend: Vue 3 + Vite +
Pinia + Element Plus (dependencies installed, pages not yet implemented).

## Contract details that are easy to get wrong

- Base path `/api/v1`; every response is `{"code":0,"message":"OK","data":...}`. Business codes and their HTTP statuses are in API.md §1.4 (`0` = success).
- Pagination is 1-based: `page` defaults to 1, `size` 1–100. Response is `content/page/size/totalElements/totalPages`, not Spring Data's raw `Page` JSON (`number`, `pageable`).
- DB columns use `snake_case`; JSON uses `camelCase`. Dates `yyyy-MM-dd`; timestamps ISO-8601 in `Asia/Shanghai`; money `DECIMAL(10,2)`.
- Roles: READER < LIBRARIAN < ADMIN; endpoint tables give the minimum role. Only ADMIN deletes books/categories or toggles reader status.
- Reader-scoped endpoints (`/borrows/my`, `/borrows/{id}/renew`, `/fines/my`) take the reader from the JWT, never from a request parameter.
- Borrow/return are single transactions. `BookRepository.findByIdForUpdate` locks the book row (`SELECT ... FOR UPDATE`) before changing `available_stock`; `ReaderRepository.findByIdForUpdate` serialises quota checks. Do not replace these with plain `findById`.
- Circulation rules live in `library.*` (`loan-days`, `max-renew`, `fine-per-day`, `overdue-cron`) and bind to `LibraryProperties`.
- The 02:00 job (`OverdueJob` → `BorrowService.markOverdue`) flips `BORROWED` → `OVERDUE` and upserts `fine` rows.

## Running things

- Backend: `cd backend` then `.\mvnw.cmd spring-boot:run` (Windows) or `./mvnw spring-boot:run`. Dev profile defaults to port 8081 and MySQL `library_db` (`library` / `library123`).
- Tests: `.\mvnw.cmd test`. Unit tests are Mockito-based; integration tests boot the app against schema `library_test` (`src/test/resources/application-test.yml`, override with `TEST_DB_URL` / `TEST_DB_USERNAME` / `TEST_DB_PASSWORD`). Create the schema once:
  `CREATE DATABASE library_test CHARACTER SET utf8mb4; GRANT ALL PRIVILEGES ON library_test.* TO 'library'@'%';`
- Frontend: `cd frontend`, `npm install`, `npm run dev` (Vite proxies `/api` to port 8081).
- Flyway migrations run on startup from `backend/src/main/resources/db/migration` (V1 baseline, V2 seed passwords). `docs/DB_SCHEMA.sql` `DROP TABLE`s everything — never point it at data you care about.
- Build: `.\mvnw.cmd clean package` (backend), `npm run build` (frontend). No CI workflow yet.

## Layout

- `backend/src/main/java/com/library/{controller,service,repository,entity,dto,config,security,common,scheduler}`
- `frontend/src/{api,components,layouts,router,stores,utils,views}` (mostly placeholders)
- `~$综合实践.docx` is a Word lock/temp file, not project content; ignore it.
