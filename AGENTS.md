# AGENTS.md

Design-phase repository: `docs/` holds the plan, API contract, and schema. There is no application code, build file, test, CI config, or git history yet — do not scaffold or "fix" a stack unless asked (ROADMAP Phase 0 covers setup).

## Sources of truth

- `docs/API.md` — REST contract: paths, roles, payloads, status/error codes. Most specific source for API behavior.
- `docs/DB_SCHEMA.sql` — runnable MySQL 8 DDL, seed data, reference queries. Most specific source for tables, columns, constraints, indexes.
- `docs/ROADMAP.md` — stack, layering, milestones. Checkboxes and dates are plans, not status.
- When changing a feature, keep all three aligned; a schema change normally needs a matching API example.

## Planned stack

Java 17 + Spring Boot 3 (Web, Spring Security/JWT, Validation, Actuator), MySQL 8, Maven, Lombok, springdoc-openapi. Frontend: Vue 3 + Vite + Pinia + Element Plus. JPA vs MyBatis-Plus is explicitly left open in ROADMAP §2 — don't assume either.

## Contract details that are easy to get wrong

- Base path `/api/v1`; every response is `{"code":0,"message":"OK","data":...}`. Business codes and their HTTP statuses are in API.md §1.4 (`0` = success).
- Pagination is 1-based: `page` defaults to 1, `size` 1–100. Response is `content/page/size/totalElements/totalPages`, not Spring Data's raw `Page` JSON (`number`, `pageable`).
- DB columns use `snake_case`; JSON uses `camelCase`. Dates `yyyy-MM-dd`; timestamps ISO-8601 in `Asia/Shanghai`; money `DECIMAL(10,2)`.
- Roles: READER < LIBRARIAN < ADMIN; endpoint tables give the minimum role. Only ADMIN deletes books/categories or toggles reader status.
- Reader-scoped endpoints (`/borrows/my`, `/borrows/{id}/renew`, `/fines/my`) take the reader from the JWT, never from a request parameter.
- Borrow and return are single transactions: lock the book row (or use `version`) so `available_stock` never goes negative (`chk_book_stock`). Defaults: 30-day loan, max 2 renewals, 0.50/day fine, configurable via `library.max-renew` / `library.fine-per-day`.
- The 02:00 daily job flips `BORROWED` → `OVERDUE` and upserts the matching `fine` row.

## Running things

- Nothing to build or test: no `pom.xml`, `package.json`, wrapper, or CI workflow exists.
- `docs/DB_SCHEMA.sql` is the only executable artifact. It `DROP TABLE`s every table before recreating them, so never point it at data you care about. It is a baseline bootstrap script, not a migration (the file itself says production should use Flyway/Liquibase). Its BCrypt seed hashes are placeholders, so seeded logins fail until real hashes are generated.
- Not a git repository yet; ROADMAP Phase 0 plans `main` / `develop` / `feature/*`.

## Layout

- `~$综合实践.docx` is a Word lock/temp file, not project content; ignore it.
