# Library Management System — API Reference

**Version:** v1.0 · **Base URL:** `/api/v1` · **Format:** JSON (UTF-8)

Backend: Spring Boot 3 · Auth: stateless JWT

---

## 1. General Conventions

### 1.1 Request

| Item | Rule |
| --- | --- |
| Base path | `/api/v1` |
| Content type | `application/json; charset=UTF-8` |
| Auth header | `Authorization: Bearer <access_token>` |
| Time format | ISO-8601, e.g. `2026-12-08T14:30:00` (server local time, `Asia/Shanghai`) |
| Date format | `yyyy-MM-dd` |
| Money | `DECIMAL(10,2)`, serialized as string or number with 2 decimals |
| Idempotency | Not required in v1 |

### 1.2 Response envelope

Every response — success or error — uses the same wrapper:

```json
{
  "code": 0,
  "message": "OK",
  "data": {}
}
```

| Field | Type | Description |
| --- | --- | --- |
| `code` | int | `0` = success; non-zero = business error code |
| `message` | string | Human-readable message (English) |
| `data` | object / array / null | Payload; `null` on errors |

### 1.3 Pagination

Request parameters:

| Param | Type | Default | Constraints |
| --- | --- | --- | --- |
| `page` | int | `1` | 1-based, ≥ 1 |
| `size` | int | `10` | 1–100 |
| `sort` | string | `createdAt,desc` | `field,asc\|desc` |

Response payload:

```json
{
  "content": [],
  "page": 1,
  "size": 10,
  "totalElements": 128,
  "totalPages": 13
}
```

### 1.4 Error codes

| HTTP | `code` | Meaning | Typical cause |
| --- | --- | --- | --- |
| 400 | `40001` | Invalid parameter | Bean validation failure, bad enum value |
| 400 | `40002` | Business rule violated | Renew limit reached, quota exceeded |
| 401 | `40100` | Unauthorized | Missing / expired / malformed token |
| 401 | `40101` | Bad credentials | Wrong username or password |
| 403 | `40300` | Forbidden | Role not allowed for this endpoint |
| 404 | `40400` | Not found | Unknown id |
| 405 | `40500` | Method not allowed | HTTP method not supported on this path |
| 409 | `40900` | Conflict | Duplicate username / ISBN, no available stock |
| 422 | `42200` | Unprocessable | Reader disabled, book off shelf |
| 429 | `42900` | Too many requests | Login rate limit exceeded |
| 500 | `50000` | Internal error | Unhandled server exception |

Error response example:

```json
{
  "code": 40900,
  "message": "No available copy for ISBN 978-7-111-12345-6",
  "data": null
}
```

### 1.5 Roles

| Role | Description |
| --- | --- |
| `READER` | Browse catalogue, view own borrows, renew, view own fines |
| `LIBRARIAN` | Everything a reader can see, plus catalogue editing and circulation desk |
| `ADMIN` | Librarian permissions plus destructive operations and user management |

Endpoint tables below use **Auth** = minimum role required.

---

## 2. Authentication

### 2.1 `POST /auth/login` — Auth: public

Request:

```json
{
  "username": "librarian01",
  "password": "ChangeMe123!"
}
```

Response `200`:

```json
{
  "code": 0,
  "message": "OK",
  "data": {
    "token": "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9...",
    "tokenType": "Bearer",
    "expiresIn": 7200,
    "user": {
      "id": 2,
      "username": "librarian01",
      "role": "LIBRARIAN"
    }
  }
}
```

Errors: `40101` bad credentials, `42200` account disabled, `42900` too many login attempts.

### 2.2 `POST /auth/register` — Auth: public

Reader self-registration. Created account always has role `READER`.

Request:

```json
{
  "username": "reader2026",
  "password": "ChangeMe123!",
  "name": "Zhang San",
  "email": "zhangsan@example.com",
  "phone": "13800000000"
}
```

Validation: `username` 4–20 chars, unique; `password` ≥ 8 chars; `email` valid format.

Response `201`:

```json
{
  "code": 0,
  "message": "OK",
  "data": {
    "userId": 15,
    "readerId": 12,
    "cardNo": "R202600012"
  }
}
```

Errors: `40900` username already exists, `40001` validation failure.

### 2.3 `GET /auth/me` — Auth: any

Response `200`:

```json
{
  "code": 0,
  "message": "OK",
  "data": {
    "id": 15,
    "username": "reader2026",
    "role": "READER",
    "reader": {
      "id": 12,
      "cardNo": "R202600012",
      "name": "Zhang San",
      "email": "zhangsan@example.com",
      "phone": "13800000000",
      "maxBorrow": 5,
      "borrowingCount": 2,
      "status": 1
    }
  }
}
```

`reader` is `null` for accounts without a reader profile.

---

## 3. Books

### 3.1 `GET /books` — Auth: any

Paginated catalogue search.

Query parameters:

| Param | Type | Required | Description |
| --- | --- | --- | --- |
| `keyword` | string | no | Matches `title`, `author`, `isbn`, `publisher` (LIKE) |
| `categoryId` | long | no | Filter by category |
| `available` | boolean | no | `true` = only books with `availableStock > 0` |
| `status` | int | no | `1` on shelf, `0` off shelf (LIBRARIAN/ADMIN only) |
| `page`, `size`, `sort` | — | no | See §1.3 |

Response `200`:

```json
{
  "code": 0,
  "message": "OK",
  "data": {
    "content": [
      {
        "id": 101,
        "isbn": "978-7-111-12345-6",
        "title": "Clean Code",
        "author": "Robert C. Martin",
        "publisher": "Prentice Hall",
        "publishDate": "2008-08-01",
        "categoryId": 3,
        "categoryName": "Programming",
        "totalStock": 5,
        "availableStock": 2,
        "coverUrl": "/covers/101.jpg",
        "location": "A2-03-11",
        "status": 1
      }
    ],
    "page": 1,
    "size": 10,
    "totalElements": 1,
    "totalPages": 1
  }
}
```

### 3.2 `GET /books/{id}` — Auth: any

Returns the book object above plus `description`. `40400` if not found.

### 3.3 `POST /books` — Auth: LIBRARIAN

Request:

```json
{
  "isbn": "978-7-111-12345-6",
  "title": "Clean Code",
  "author": "Robert C. Martin",
  "publisher": "Prentice Hall",
  "publishDate": "2008-08-01",
  "categoryId": 3,
  "totalStock": 5,
  "coverUrl": "/covers/101.jpg",
  "location": "A2-03-11",
  "description": "A handbook of agile software craftsmanship."
}
```

Rules: `isbn` unique; `categoryId` must exist; `totalStock` ≥ 0. On create, `availableStock = totalStock`.

Response `201`: created book object.

Errors: `40900` duplicate ISBN, `40400` unknown category, `40001` validation failure.

### 3.4 `PUT /books/{id}` — Auth: LIBRARIAN

Same body as §3.3 (all fields optional, partial update supported).

`totalStock` may be changed; `availableStock` is adjusted by the same delta and must not become negative, otherwise `40002`.

Response `200`: updated book object.

### 3.5 `DELETE /books/{id}` — Auth: ADMIN

Hard delete. Rejected with `40900` if any borrow record references the book; set `status = 0` (off shelf) instead.

Response `200`: `data` = `null`.

---

## 4. Categories

| Method | Path | Auth | Description |
| --- | --- | --- | --- |
| GET | `/categories` | any | Full category tree (no pagination) |
| POST | `/categories` | LIBRARIAN | Create category |
| PUT | `/categories/{id}` | LIBRARIAN | Update category |
| DELETE | `/categories/{id}` | ADMIN | Delete; rejected (`40900`) if books or child categories exist |

`POST` request:

```json
{
  "name": "Programming",
  "code": "PROG",
  "parentId": null,
  "sortOrder": 10
}
```

`GET` response:

```json
{
  "code": 0,
  "message": "OK",
  "data": [
    {
      "id": 3,
      "name": "Programming",
      "code": "PROG",
      "parentId": null,
      "sortOrder": 10,
      "children": [
        { "id": 4, "name": "Java", "code": "JAVA", "parentId": 3, "sortOrder": 1, "children": [] }
      ]
    }
  ]
}
```

---

## 5. Circulation

### 5.1 `POST /borrows` — Auth: LIBRARIAN

Create a borrow record at the circulation desk.

Request:

```json
{
  "readerId": 12,
  "bookId": 101,
  "loanDays": 30
}
```

`loanDays` is optional; default `30`.

Preconditions (all validated inside one transaction):

1. Reader exists and `status = 1`.
2. Book exists, `status = 1`, `availableStock > 0`.
3. Reader's active borrow count < `maxBorrow`.
4. Book row is locked (`SELECT ... FOR UPDATE` or optimistic lock on `version`) before decrementing `availableStock`.

Response `201`:

```json
{
  "code": 0,
  "message": "OK",
  "data": {
    "id": 5001,
    "readerId": 12,
    "bookId": 101,
    "borrowDate": "2026-12-08T14:30:00",
    "dueDate": "2027-01-07T14:30:00",
    "returnDate": null,
    "status": "BORROWED",
    "renewCount": 0,
    "fineAmount": 0.00
  }
}
```

Errors: `40900` no available stock, `42200` reader disabled / book off shelf, `40002` borrow quota exceeded.

### 5.2 `PUT /borrows/{id}/return` — Auth: LIBRARIAN

Request (optional):

```json
{ "remark": "Returned in good condition" }
```

Effects: sets `returnDate`, `status = RETURNED`, increments `availableStock`, computes and stores the fine if overdue.

Response `200`: updated borrow record, including `fineAmount`.

Errors: `40400` not found, `40900` already returned.

### 5.3 `PUT /borrows/{id}/renew` — Auth: READER (own record) / LIBRARIAN

No request body.

Rules:

- Record status must be `BORROWED` (not `OVERDUE`, not `RETURNED`).
- `renewCount < 2` (configurable `library.max-renew`).
- New `dueDate = current dueDate + library.loan-days` (default 30 days).

Response `200`: updated borrow record.

Errors: `40002` renew limit reached, `42200` record overdue, `40300` not the record owner.

### 5.4 `GET /borrows/my` — Auth: READER

Paginated list of the current reader's records.

Query: `status` (`BORROWED` | `OVERDUE` | `RETURNED`), `page`, `size`, `sort`.

Response item:

```json
{
  "id": 5001,
  "bookId": 101,
  "bookTitle": "Clean Code",
  "bookIsbn": "978-7-111-12345-6",
  "borrowDate": "2026-12-08T14:30:00",
  "dueDate": "2027-01-07T14:30:00",
  "returnDate": null,
  "status": "BORROWED",
  "renewCount": 0,
  "overdueDays": 0,
  "fineAmount": 0.00
}
```

`overdueDays` is the current number of days past due (`0` for returned records).
Borrow responses also carry `readerName`, `readerCardNo` and `remark` for desk display.

### 5.5 `GET /borrows` — Auth: LIBRARIAN

Circulation desk list with filters: `readerId`, `bookId`, `keyword` (reader name / card no / book title), `status`, `borrowDateFrom`, `borrowDateTo`, plus pagination.

### 5.6 `GET /borrows/overdue` — Auth: LIBRARIAN

Records whose `status = OVERDUE` or (`status = BORROWED` and `dueDate < now`). Same item shape as §5.4 with `overdueDays` computed.

---

## 6. Readers

| Method | Path | Auth | Description |
| --- | --- | --- | --- |
| GET | `/readers` | LIBRARIAN | Paginated list; filters: `keyword` (name / card no / phone), `status` |
| GET | `/readers/{id}` | LIBRARIAN | Reader detail with `borrowingCount` and active records |
| PUT | `/readers/{id}` | LIBRARIAN | Update profile fields (`name`, `email`, `phone`, `maxBorrow`) |
| PUT | `/readers/{id}/status` | ADMIN | Enable / disable reader account |

`GET /readers/{id}` returns the reader plus its current loans:

```json
{
  "code": 0,
  "message": "OK",
  "data": {
    "id": 12,
    "cardNo": "R202600001",
    "name": "Zhang San",
    "email": "reader@library.dev",
    "phone": "13800000001",
    "status": 1,
    "maxBorrow": 5,
    "borrowingCount": 1,
    "activeBorrows": [
      {
        "id": 5001,
        "bookId": 101,
        "bookTitle": "Clean Code",
        "borrowDate": "2026-12-09",
        "dueDate": "2027-01-08",
        "status": "BORROWED",
        "overdueDays": 0
      }
    ]
  }
}
```

`activeBorrows` uses the §5.4 item shape (`BORROWED` or `OVERDUE` only).

`PUT /readers/{id}/status` request:

```json
{ "status": 0 }
```

Disabling a reader also disables the linked `sys_user` account; existing borrow records are kept.

---

## 7. Fines

Read-only in v1 — payment is out of scope.

| Method | Path | Auth | Description |
| --- | --- | --- | --- |
| GET | `/fines/my` | READER | Current reader's fines; filter `status` (`UNPAID` \| `PAID` \| `WAIVED`) |
| GET | `/fines` | LIBRARIAN | All fines; filters `status`, `readerId`, pagination |

Fine item:

```json
{
  "id": 301,
  "borrowId": 5001,
  "amount": 3.50,
  "status": "UNPAID",
  "paidAt": null,
  "createdAt": "2027-01-10T02:00:00"
}
```

Fine rate: `0.50` per overdue day (configurable `library.fine-per-day`), computed by the daily scheduled job and finalized at return time.

---

## 8. Reports

### 8.1 `GET /reports/summary` — Auth: LIBRARIAN

Query: `from`, `to` (`yyyy-MM-dd`, default = last 30 days, inclusive). `borrowTrend` has one
zero-filled point per day in the range; `topBooks` is capped at 5 and ordered by borrow
count; `categoryDistribution` counts titles per category.

Response `200`:

```json
{
  "code": 0,
  "message": "OK",
  "data": {
    "totalBooks": 1240,
    "totalAvailable": 932,
    "totalReaders": 318,
    "activeBorrows": 96,
    "overdueBorrows": 7,
    "unpaidFineTotal": 42.50,
    "borrowTrend": [
      { "date": "2026-12-01", "borrowCount": 12, "returnCount": 9 }
    ],
    "topBooks": [
      { "bookId": 101, "title": "Clean Code", "borrowCount": 34 }
    ],
    "categoryDistribution": [
      { "categoryId": 3, "categoryName": "Programming", "bookCount": 210 }
    ]
  }
}
```

---

## 9. Endpoint Index

| Method | Path | Auth | Summary |
| --- | --- | --- | --- |
| POST | `/auth/login` | public | Login, issue JWT |
| POST | `/auth/register` | public | Reader self-registration |
| GET | `/auth/me` | any | Current user profile |
| GET | `/books` | any | Search catalogue |
| GET | `/books/{id}` | any | Book detail |
| POST | `/books` | LIBRARIAN | Create book |
| PUT | `/books/{id}` | LIBRARIAN | Update book |
| DELETE | `/books/{id}` | ADMIN | Delete book |
| GET | `/categories` | any | Category tree |
| POST | `/categories` | LIBRARIAN | Create category |
| PUT | `/categories/{id}` | LIBRARIAN | Update category |
| DELETE | `/categories/{id}` | ADMIN | Delete category |
| POST | `/borrows` | LIBRARIAN | Borrow a book |
| PUT | `/borrows/{id}/return` | LIBRARIAN | Return a book |
| PUT | `/borrows/{id}/renew` | READER / LIBRARIAN | Renew a borrow |
| GET | `/borrows/my` | READER | My borrow records |
| GET | `/borrows` | LIBRARIAN | Circulation list |
| GET | `/borrows/overdue` | LIBRARIAN | Overdue list |
| GET | `/readers` | LIBRARIAN | Reader list |
| GET | `/readers/{id}` | LIBRARIAN | Reader detail |
| PUT | `/readers/{id}` | LIBRARIAN | Update reader |
| PUT | `/readers/{id}/status` | ADMIN | Enable / disable reader |
| GET | `/fines/my` | READER | My fines |
| GET | `/fines` | LIBRARIAN | All fines |
| GET | `/reports/summary` | LIBRARIAN | Dashboard statistics |

---

## 10. Implementation Notes

- **Auth filter:** `JwtAuthenticationFilter` runs before Spring Security's username/password filter; missing token on a public path is not an error.
- **Method security:** use `@PreAuthorize("hasAnyRole('LIBRARIAN','ADMIN')")` at the controller or service layer.
- **Ownership check:** `GET /borrows/my`, `PUT /borrows/{id}/renew` and `GET /fines/my` must derive the reader from the token, never from a request parameter.
- **Transactions:** borrow and return are `@Transactional`; stock updates happen inside the same transaction as the record insert/update.
- **Scheduled job:** daily at `02:00`, mark `BORROWED` records with `dueDate < now` as `OVERDUE` and create/update the `fine` row.
- **Docs:** OpenAPI UI at `/swagger-ui.html`, JSON at `/v3/api-docs`.
- **CORS:** allow only the frontend origin configured by `app.cors.allowed-origins`.
