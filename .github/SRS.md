# Digital Wallet API — Software Requirements Specification v1.0

**Tech Stack:** Spring Boot 3.3 | MySQL 8 | Java 21  
**Status:** Draft | **Date:** May 2025

---

## 1. Introduction

### 1.2 System Scope
- Create and manage digital wallet accounts
- Deposit money into wallet
- Withdraw money from wallet
- Transfer money between 2 accounts (most complex, requires concurrency handling)
- Query transaction history with pagination
- Global error handling with standard HTTP status codes

### 1.4 Definitions

| Term | Explanation |
|------|-------------|
| API | Application Programming Interface |
| SRS | Software Requirements Specification |
| AC | Acceptance Criteria |
| UC | Use Case |
| BigDecimal | Precise number type in Java, mandatory for monetary values |
| Idempotency | Calling API multiple times yields same result as calling once |
| Optimistic Lock | `@Version` mechanism to avoid conflict on concurrent updates |
| Pessimistic Lock | `SELECT FOR UPDATE` — hard lock to ensure reading latest data in transaction |
| Race Condition | Bug when 2+ requests access same resource concurrently, causing wrong balance |
| Deadlock | A waits for B to release, B waits for A → both stuck |
| ACID | Atomicity, Consistency, Isolation, Durability — database transaction properties |

---

## 2. Business Model

### 2.1 Account Entity
- `accountNumber` is unique system-wide, format: `"VW-XXXXXX"` (6 digits)
- `balance` always >= 0 (no negative balance allowed)
- `balance` uses type `BigDecimal(19,4)` — precise to 4 decimal places
- `@Version` for Optimistic Locking — prevents 2 concurrent requests updating balance simultaneously
- `createdAt` cannot be changed after creation (`updatable = false`)
- `ownerName`: 2–100 characters, cannot be blank

### 2.2 Transaction Entity (Immutable)
A transaction record, once saved, **CANNOT** be modified or deleted.

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT AUTO_INCREMENT | Primary key |
| source_account_id | BIGINT (FK, nullable) | NULL for DEPOSIT |
| target_account_id | BIGINT (FK, nullable) | NULL for WITHDRAW |
| amount | DECIMAL(19,4) | Amount, always > 0 |
| type | ENUM(DEPOSIT, WITHDRAW, TRANSFER) | Transaction type |
| status | ENUM(SUCCESS, FAILED) | Processing result |
| description | VARCHAR(255) | Note, can be null |
| created_at | DATETIME | Creation time, immutable |

### 2.3 Transaction Status Rules
`Transaction.status` can only be `SUCCESS` or `FAILED`. System v1 processes synchronously — success saves `SUCCESS`, exception triggers rollback and does NOT save transaction (or saves `FAILED` for audit). No `PENDING` state in this scope.

### 2.4 Balance Rules

**Key invariant:** The balance of any Account at any time must equal total DEPOSIT + TRANSFER_IN minus total WITHDRAW + TRANSFER_OUT.

| Transaction Type | Precondition | Balance Change |
|-----------------|--------------|----------------|
| Deposit | amount > 0 | balance = balance + amount |
| Withdraw | amount > 0 AND amount <= current balance | balance = balance - amount |
| Transfer | amount > 0 AND source.balance >= amount AND source != target | source.balance -= amount; target.balance += amount |

---

## 3. Functional Requirements

### UC-01 — Create Wallet Account `POST /api/v1/wallets`

**Business Description:** User calls API to create a new wallet account. System auto-generates `accountNumber` in format `VW-XXXXXX`, initializes `balance = 0`, saves to DB, returns created Account info.

**Request Body:**

| Field | Type | Required | Validation |
|-------|------|----------|------------|
| ownerName | String | Yes | Not blank, 2–100 chars, not only whitespace |

**accountNumber Generation Rules:**
- Format: `"VW-"` + 6-digit zero-padded sequence. E.g.: `VW-000001`, `VW-000042`
- Derived from `count() + 1`. E.g.: 5 accounts → 6th is `VW-000006`
- `accountNumber` must be UNIQUE in accounts table (DB constraint)
- After generation, check EXISTS? if duplicate (concurrent case), retry

**Acceptance Criteria:**

| AC | Description | Input | Expected |
|----|-------------|-------|----------|
| AC-01-01 | Successful creation with valid ownerName | `{"ownerName":"Nguyen Van A"}` | HTTP 201, AccountResponse with accountNumber, balance=0 |
| AC-01-02 | ownerName is blank | `{"ownerName":""}` | HTTP 400, message: "Ten chu tai khoan khong duoc de trong" |
| AC-01-03 | ownerName is only whitespace | `{"ownerName":" "}` | HTTP 400, validation fail |
| AC-01-04 | ownerName too short (1 char) | `{"ownerName":"A"}` | HTTP 400, message: "Ten phai tu 2-100 ky tu" |
| AC-01-05 | Call twice with same ownerName | `{"ownerName":"Nguyen Van A"} x2` | HTTP 201 both times, 2 different accountNumbers (ownerName is not unique) |

**Response (HTTP 201):**
```json
{ "id": 1, "ownerName": "Nguyen Van A", "accountNumber": "VW-000001", "balance": 0, "createdAt": "2025-05-01T10:00:00" }
```

---

### UC-02 — Get Account Info `GET /api/v1/wallets/{accountNumber}`

**Business Description:** Returns current Account info including current balance. READ-ONLY operation, no transaction needed.

**Path Variable:**

| Field | Type | Required | Validation |
|-------|------|----------|------------|
| accountNumber | String | Yes | Format VW-XXXXXX, must exist in DB |

**Acceptance Criteria:**

| AC | Description | Input | Expected |
|----|-------------|-------|----------|
| AC-02-01 | accountNumber exists | `GET /api/v1/wallets/VW-000001` | HTTP 200, full AccountResponse |
| AC-02-02 | accountNumber not found | `GET /api/v1/wallets/VW-999999` | HTTP 404, message: "Tai khoan VW-999999 khong ton tai" |
| AC-02-03 | Wrong format (missing VW- prefix) | `GET /api/v1/wallets/000001` | HTTP 404 (not found) |

---

### UC-03 — Deposit `POST /api/v1/wallets/{accountNumber}/deposit`

**Business Description:** Increases Account balance by `amount`. After deposit, saves Transaction with `type=DEPOSIT`, `source=null`, `target=account`.

**Request Body:**

| Field | Type | Required | Validation |
|-------|------|----------|------------|
| amount | BigDecimal | Yes | Minimum 1000 (VND), not negative, not 0 |

**Processing Steps:**
1. **Validate input** — Check amount != null, amount >= 1000. If invalid → 400 immediately, NO DB query.
2. **Find account** — `accountRepo.findByAccountNumber()`. If not found → throw AppException 404.
3. **Update balance** — `account.setBalance(account.getBalance().add(amount))`. Use `.add()` not `+`.
4. **Save account** — `accountRepo.save(account)`. `@Version` auto-increments → Optimistic Lock.
5. **Save transaction** — Create `Transaction(target=account, amount, type=DEPOSIT, status=SUCCESS)`.
6. **Return response** — `TransactionResponse` with id, amount, type, status, createdAt.

**Acceptance Criteria:**

| AC | Description | Input | Expected |
|----|-------------|-------|----------|
| AC-03-01 | Deposit 500,000 VND to valid account | `{"amount":500000}` | HTTP 200, balance +500000, transaction with type=DEPOSIT |
| AC-03-02 | amount = 0 | `{"amount":0}` | HTTP 400, "So tien toi thieu la 1,000d" |
| AC-03-03 | Negative amount | `{"amount":-50000}` | HTTP 400, validation fail |
| AC-03-04 | amount < 1000 | `{"amount":500}` | HTTP 400, "So tien toi thieu la 1,000d" |
| AC-03-05 | amount = null | `{"amount":null}` | HTTP 400, "So tien khong duoc de trong" |
| AC-03-06 | accountNumber not found | `POST /wallets/VW-999999/deposit` | HTTP 404 |
| AC-03-07 | Multiple consecutive deposits | 500000 x3 | Balance = 1,500,000 (each a separate transaction) |

---

### UC-04 — Withdraw `POST /api/v1/wallets/{accountNumber}/withdraw`

**Business Description:** Decreases Account balance by `amount`. **HIGH RACE CONDITION RISK** — requires Pessimistic Lock to ensure reading latest balance before checking. If 2 requests withdraw simultaneously, only 1 succeeds.

> **IMPORTANT:** Must call `accountRepo.findByIdWithLock()` (`SELECT FOR UPDATE`) before checking balance. Using regular `findByAccountNumber()` may read stale balance before another transaction commits → overdraft bug!

**Processing Steps:**
1. **Validate input** — amount != null, amount >= 1000. Return 400 if invalid.
2. **Find account (no lock)** — `findByAccountNumber()` to get id. If 404 → throw.
3. **Lock DB row** — `findByIdWithLock(id)` → `SELECT ... FOR UPDATE`. DB locks this row.
4. **Check balance** — `source.getBalance().compareTo(amount) < 0` → throw 400 "So du khong du".
5. **Subtract balance** — `account.setBalance(account.getBalance().subtract(amount))`.
6. **Save account** — `accountRepo.save()`. Lock released when `@Transactional` ends.
7. **Save transaction** — `Transaction(source=account, target=null, type=WITHDRAW, status=SUCCESS)`.

**Acceptance Criteria:**

| AC | Description | Input | Expected |
|----|-------------|-------|----------|
| AC-04-01 | Valid withdrawal, sufficient balance | balance=500k, withdraw 200k | HTTP 200, balance=300k, WITHDRAW SUCCESS |
| AC-04-02 | Withdraw exactly balance amount | balance=500k, withdraw 500k | HTTP 200, balance=0 |
| AC-04-03 | Withdraw exceeds balance | balance=500k, withdraw 600k | HTTP 400, "So du khong du" |
| AC-04-04 | Balance = 0, any withdrawal | balance=0, withdraw 1000 | HTTP 400, "So du khong du" |
| AC-04-05 | amount < 1000 | `{"amount":500}` | HTTP 400, validation error |
| AC-04-06 | Concurrency: 2 requests withdraw 400k simultaneously, balance=500k | 2 threads simultaneously | 1 success (balance=100k), 1 fail (HTTP 400). No overdraft. |

---

### UC-05 — Transfer `POST /api/v1/wallets/{accountNumber}/transfer`

**Business Description:** Most **complex** operation. Transfers money from source to target account. Entire process (debit source + credit target + save transaction) must be 1 ACID transaction — if any step fails, everything rolls back.

**Request Body:**

| Field | Type | Required | Validation |
|-------|------|----------|------------|
| targetAccountNumber | String | Yes | Not blank, must exist in DB, different from source |
| amount | BigDecimal | Yes | Minimum 1000, not negative |
| description | String | No | Note, max 255 chars, can be null/empty |

> **DEADLOCK PREVENTION:** Always lock 2 accounts in ascending ID order. E.g.: A(id=3) transfers to B(id=7) → lock id=3 first, id=7 second. If B(id=7) transfers to A(id=3) concurrently → also locks id=3 first → no deadlock as both lock in same order.

**Processing Steps:**
1. **Validate input** — amount >= 1000, targetAccountNumber not blank.
2. **Self-transfer check** — source == target → 400 "Khong the chuyen cho chinh minh".
3. **Find both accounts** — Find source and target. If either not found → 404.
4. **Determine lock order** — `first = account with smaller id`, `second = account with larger id`.
5. **Lock in order** — `findByIdWithLock(first.id)` → `findByIdWithLock(second.id)`. DB holds locks until `@Transactional` ends.
6. **Re-read after lock** — After locking, call `findByIdWithLock` again to get latest data (avoid stale read).
7. **Check balance** — `source.balance >= amount`. If insufficient → rollback + 400.
8. **Execute transfer** — `source.balance -= amount; target.balance += amount`. Both operations in same `@Transactional`.
9. **Save both accounts** — `save(source); save(target)`. JPA flushes both in same transaction.
10. **Save transaction** — `Transaction(source=source, target=target, type=TRANSFER, status=SUCCESS)`.
11. **Commit** — `@Transactional` auto-commits. Locks released.

**Acceptance Criteria:**

| AC | Description | Input | Expected |
|----|-------------|-------|----------|
| AC-05-01 | Valid transfer, sufficient balance | A:500k transfers B:0 → 200k | A=300k, B=200k, 1 TRANSFER SUCCESS transaction |
| AC-05-02 | Transfer exceeds balance | A:500k transfers 600k | HTTP 400, "So du khong du de chuyen khoan", both balances unchanged |
| AC-05-03 | Self-transfer | source = target = VW-000001 | HTTP 400, "Khong the chuyen tien cho chinh minh" |
| AC-05-04 | Target not found | targetAccountNumber = VW-999999 | HTTP 404, source balance unchanged |
| AC-05-05 | Transfer exactly full balance | A:500k transfers 500k | A=0, B+500k, TRANSFER SUCCESS |
| AC-05-06 | Concurrency: A→B and B→A simultaneously | 2 reverse threads | Both succeed (if sufficient balance), no deadlock, correct balances |
| AC-05-07 | description = null | `{"targetAccountNumber":"VW-000002","amount":50000}` | HTTP 200, transaction description = null |

---

### UC-06 — Transaction History `GET /api/v1/wallets/{accountNumber}/transactions?page=0&size=10`

**Business Description:** Returns list of transactions related to account (both source and target roles), sorted descending by time (newest first), with pagination.

**Query Parameters:**

| Field | Type | Required | Validation |
|-------|------|----------|------------|
| page | int | No | Page number, starts at 0. Default: 0 |
| size | int | No | Records per page. Default: 10. Max: 100 |

**Data Retrieval Rules:**
- Fetch transactions where `source_account_id = accountId` OR `target_account_id = accountId`
- `ORDER BY created_at DESC` (newest first)
- Use Spring Data `Pageable`, do NOT load all into RAM
- Return `Page` with `totalElements`, `totalPages`, `content`

**Acceptance Criteria:**

| AC | Description | Input | Expected |
|----|-------------|-------|----------|
| AC-06-01 | Account with transactions | `page=0&size=10` | HTTP 200, Page, descending by createdAt |
| AC-06-02 | Account with no transactions | newly created account, page=0 | HTTP 200, content=[], totalElements=0 |
| AC-06-03 | accountNumber not found | `GET /wallets/VW-999999/transactions` | HTTP 404 |
| AC-06-04 | Correct pagination | 15 transactions, page=1&size=10 | 5 transactions on page 2, totalPages=2, totalElements=15 |
| AC-06-05 | Transfer shown on both sides | A→B transfer | Transaction appears in both A and B history |

---

## 4. Non-Functional Requirements

### 4.1 Monetary Data Safety

| Aspect | Rule | Level |
|--------|------|-------|
| Money type | All monetary values must use `BigDecimal(19,4)`, NEVER use double/float/long | Mandatory |
| Comparison | Use `.compareTo()` instead of `==`, `>`, `<` | Mandatory |
| Calculation | Use `.add()`, `.subtract()`, `.multiply()` from BigDecimal | Mandatory |
| Display | Return BigDecimal in JSON, no round-off | Mandatory |

### 4.2 Concurrency Handling

| Mechanism | Description | Purpose |
|-----------|-------------|---------|
| Optimistic Lock | All Entities use `@Version`. JPA auto-increments version on each save. | If 2 transactions update same record, 2nd gets OptimisticLockException → Spring retry or return 409 |
| Pessimistic Lock | `findByIdWithLock()` uses `@Lock(PESSIMISTIC_WRITE)` → `SELECT FOR UPDATE` | For Withdraw and Transfer to ensure reading latest balance before checking |
| Deadlock Prevention | Lock accounts in ascending ID order in Transfer | Ensures 2 reverse transfers don't cause deadlock |

### 4.3 ACID Transactions

| Property | How Achieved | Purpose |
|----------|-------------|---------|
| Atomicity | Transfer: debit source + credit target + save transaction in 1 `@Transactional` | If any step fails, everything rolls back |
| Consistency | Balance never negative. Invariant enforced at both application and DB level | `CHECK constraint` in MySQL (balance >= 0) |
| Isolation | Default: `REPEATABLE_READ` (MySQL InnoDB). Sufficient for operations in this scope. | Avoid dirty reads |
| Durability | When transaction commits, data written to disk (InnoDB WAL) | Ensure data not lost on crash |

### 4.4 Error Response Format
All error responses must follow standard format. **NEVER return HTML error page.**

```json
{
  "timestamp": "2025-05-01T10:00:00",
  "status": 400,
  "message": "So du khong du de chuyen khoan",
  "errors": {
    "amount": "So tien toi thieu la 1,000d"
  }
}
```

| HTTP Status | When to Use |
|-------------|-------------|
| 200 OK | Successful read operation (GET) |
| 201 Created | Successful creation (POST create account) |
| 400 Bad Request | Invalid input, business rule violation (insufficient balance, self-transfer...) |
| 404 Not Found | accountNumber does not exist |
| 409 Conflict | OptimisticLockException (concurrent version conflict) |
| 500 Internal Server Error | Unhandled system error |

### 4.5 Performance
- `getHistory()` must use `Pageable`, do NOT load all transactions into RAM
- Avoid N+1 queries: use `FetchType.LAZY`, only join when needed
- Index on `accounts.account_number` (UNIQUE index from DB)
- Index on `transactions.source_account_id` and `transactions.target_account_id`
- No `@Transactional` on READ-ONLY method `getAccount()` to reduce lock overhead

---

## 5. Database Schema

### 5.1 Table: `accounts`

| Column | Type | Constraint | Notes |
|--------|------|------------|-------|
| id | BIGINT | NOT NULL PRIMARY KEY AUTO_INCREMENT | |
| owner_name | VARCHAR(100) | NOT NULL | |
| account_number | VARCHAR(20) | NOT NULL UNIQUE | UNIQUE index, format VW-XXXXXX |
| balance | DECIMAL(19,4) | NOT NULL DEFAULT 0 | CHECK (balance >= 0) |
| created_at | DATETIME | NOT NULL | |
| updated_at | DATETIME | | |
| version | BIGINT | NOT NULL DEFAULT 0 | Optimistic locking |

### 5.2 Table: `transactions`

| Column | Type | Constraint | Notes |
|--------|------|------------|-------|
| id | BIGINT | NOT NULL PRIMARY KEY AUTO_INCREMENT | |
| source_account_id | BIGINT | NULL | FK → accounts.id, NULL for DEPOSIT |
| target_account_id | BIGINT | NULL | FK → accounts.id, NULL for WITHDRAW |
| amount | DECIMAL(19,4) | NOT NULL | CHECK (amount > 0) |
| type | ENUM('DEPOSIT','WITHDRAW','TRANSFER') | NOT NULL | |
| status | ENUM('SUCCESS','FAILED') | NOT NULL | |
| description | VARCHAR(255) | NULL | |
| created_at | DATETIME | NOT NULL | INDEX for fast history query |

### 5.3 Required Indexes

| Index Name | On Column | Type | Reason |
|------------|-----------|------|--------|
| UK_account_number | accounts(account_number) | UNIQUE | Fast account lookup, ensure uniqueness |
| IDX_tx_source | transactions(source_account_id) | INDEX | Query history by source |
| IDX_tx_target | transactions(target_account_id) | INDEX | Query history by target |
| IDX_tx_created | transactions(created_at DESC) | INDEX | Sort by time |

---

## 6. API Reference Summary

| Method | Endpoint | UC | Function | HTTP OK |
|--------|----------|----|----------|---------|
| POST | `/api/v1/wallets` | UC-01 | Create account | 201 |
| GET | `/api/v1/wallets/{accountNumber}` | UC-02 | Get account info | 200 |
| POST | `/api/v1/wallets/{accountNumber}/deposit` | UC-03 | Deposit | 200 |
| POST | `/api/v1/wallets/{accountNumber}/withdraw` | UC-04 | Withdraw | 200 |
| POST | `/api/v1/wallets/{accountNumber}/transfer` | UC-05 | Transfer | 200 |
| GET | `/api/v1/wallets/{accountNumber}/transactions` | UC-06 | Transaction history | 200 |

---

## 7. Transfer Flow

| Step | Action |
|------|--------|
| Start | Receive `POST /{accountNumber}/transfer` |
| B1 Validate | Check amount >= 1000, targetAccountNumber not blank → 400 if invalid |
| B2 Self-check | source == target → 400 "Khong the chuyen cho chinh minh" |
| B3 Find accounts | Find source and target. Either missing → rollback + 404 |
| B4 Order lock | Determine first = min(source.id, target.id), second = max(...) |
| B5 Lock first | SELECT FOR UPDATE on account with smaller id |
| B6 Lock second | SELECT FOR UPDATE on account with larger id |
| B7 Re-read | Re-read both accounts after lock (avoid stale read) |
| B8 Balance check | source.balance < amount → rollback + 400 "So du khong du" |
| B9 Debit | source.balance -= amount; save(source) |
| B10 Credit | target.balance += amount; save(target) |
| B11 Log | Save Transaction(type=TRANSFER, status=SUCCESS) |
| Commit | @Transactional auto-commits, locks released |
| End | Return HTTP 200 + TransactionResponse |

---

## 8. Common Coding Mistakes

### 8.1 Business Logic Errors

| Common Mistake | Consequence | Fix |
|---------------|-------------|-----|
| Using double for money | `double a = 0.1 + 0.2; // = 0.30000000000000004` | Always use `BigDecimal(19,4)` |
| Forgetting `@Transactional` on transfer | If exception after debiting source, target never credited → money lost | Mandatory `@Transactional` on `transfer()` |
| No lock before balance check | Thread 1 reads balance=500k, Thread 2 reads 500k, both withdraw 400k → overdraft | Use `PESSIMISTIC_WRITE` before checking |
| Reverse lock order | A→B locks A then B, B→A locks B then A → deadlock | Always lock in ascending ID order |
| Comparing BigDecimal with `==` | `new BigDecimal("1.0") == new BigDecimal("1.00")` → false | Use `.compareTo() == 0` |
| Using `FetchType.EAGER` carelessly | Loads hundreds of transactions per account into RAM | Use LAZY + Pageable for history |

### 8.2 Pre-deployment Checklist
- [ ] All monetary fields use `BigDecimal(precision=19, scale=4)`
- [ ] `transfer()` method has `@Transactional`
- [ ] `findByIdWithLock()` called before balance check (withdraw, transfer)
- [ ] Lock 2 accounts in ascending ID order in `transfer()`
- [ ] No process allows balance < 0
- [ ] `GlobalExceptionHandler` catches all `Exception`, `AppException`, `MethodArgumentNotValidException`
- [ ] All error responses return JSON (no HTML)
- [ ] `getHistory()` uses `Pageable`, no load-all
- [ ] Unit tests: deposit, withdraw (sufficient, insufficient), transfer (valid, insufficient, self-transfer)
- [ ] DB has CHECK constraints: `balance >= 0`, `amount > 0`
- [ ] Indexes on `account_number` (UNIQUE), `source_account_id`, `target_account_id`
