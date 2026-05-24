# N+1 Query Problem trong Spring Data JPA

## Giới thiệu vấn đề

### N+1 là gì?

N+1 là một anti-pattern phổ biến trong ORM (như Hibernate/JPA), xảy ra khi:
- **1 query** lấy về danh sách N records
- Với **mỗi record**, ORM phát sinh thêm **1 query** để load các quan hệ liên quan

Tổng số query thực tế: **1 + N** (hoặc **1 + 2N** nếu mỗi entity có 2 quan hệ cần load).

---

### Bối cảnh gặp phải

Trong dự án **Digital Wallet**, endpoint lấy lịch sử giao dịch theo `accountNumber`:

```java
// TransactionRepository.java
@Query("SELECT t FROM Transaction t WHERE t.sourceAccount.accountNumber = :accountNumber 
       OR t.targetAccount.accountNumber = :accountNumber")
Page<Transaction> findByAccountNumber(String accountNumber, Pageable pageable);
```

```java
// Transaction.java
@ManyToOne(fetch = FetchType.LAZY)
@JoinColumn(name = "source_account_id")
private Account sourceAccount;

@ManyToOne(fetch = FetchType.LAZY)
@JoinColumn(name = "target_account_id")
private Account targetAccount;
```

```java
// WalletServiceImpl.java
Page<Transaction> transactionsPage = transactionRepository.findByAccountNumber(accountNumber, pageable);

// Mỗi lần mapToTransactionDTO() gọi getSourceAccount() / getTargetAccount()
// → Hibernate lazy load → 1 query cho mỗi association
transactionsPage.getContent().stream().map(ObjectMapper::mapToTransactionDTO).toList();
```

### Thứ tự các query được sinh ra

```
Query 1:  SELECT t.* FROM transactions WHERE ...       ← lấy N transaction
Query 2:  SELECT a.* FROM accounts WHERE id = 5        ← sourceAccount của tx[0]
Query 3:  SELECT a.* FROM accounts WHERE id = 12       ← targetAccount của tx[0]
Query 4:  SELECT a.* FROM accounts WHERE id = 5        ← sourceAccount của tx[1]
Query 5:  SELECT a.* FROM accounts WHERE id = 7        ← targetAccount của tx[1]
...                                                     ← tối đa 2N + 1 queries
```

---

### Vấn đề bổ sung: Implicit INNER JOIN

JPQL path navigation `t.sourceAccount.accountNumber` sinh ra **implicit INNER JOIN**:

```sql
-- Hibernate sinh ra:
INNER JOIN accounts sa ON t.source_account_id = sa.id
INNER JOIN accounts ta ON t.target_account_id = ta.id
WHERE sa.account_number = ? OR ta.account_number = ?
```

Vì là INNER JOIN, những transaction có FK = NULL sẽ bị loại:
- **DEPOSIT**: `source_account_id = NULL` → bị loại khỏi kết quả
- **WITHDRAWAL**: `target_account_id = NULL` → bị loại khỏi kết quả

---

### Tại sao code không crash?

`application.yml` không có `spring.jpa.open-in-view=false` → Spring Boot mặc định là **`true`**.

**Open Session in View (OSIV)** giữ Hibernate Session sống suốt vòng đời HTTP request, nên lazy load vẫn hoạt động dù service method không có `@Transactional`. OSIV che giấu N+1 thay vì fix nó.

---

## Giải pháp

### Dùng `LEFT JOIN FETCH` + tách `countQuery`

```java
@Query(
    value = """
        SELECT t FROM Transaction t
        LEFT JOIN FETCH t.sourceAccount
        LEFT JOIN FETCH t.targetAccount
        WHERE t.sourceAccount.accountNumber = :accountNumber
           OR t.targetAccount.accountNumber = :accountNumber
        """,
    countQuery = """
        SELECT COUNT(t) FROM Transaction t
        LEFT JOIN t.sourceAccount
        LEFT JOIN t.targetAccount
        WHERE t.sourceAccount.accountNumber = :accountNumber
           OR t.targetAccount.accountNumber = :accountNumber
        """
)
Page<Transaction> findByAccountNumber(String accountNumber, Pageable pageable);
```

### Giải thích từng thay đổi

#### `LEFT JOIN FETCH` thay vì implicit join

| | Implicit join | `LEFT JOIN FETCH` |
|---|---|---|
| Loại JOIN | INNER JOIN | LEFT JOIN |
| NULL FK | Bị loại khỏi kết quả | Được giữ lại |
| Load entity | Lazy (N+1) | Eager trong 1 query |

`FETCH` yêu cầu Hibernate **load dữ liệu vào entity object** ngay trong query đầu tiên, thay vì trì hoãn đến lúc truy cập.

#### Tách `countQuery`

Khi trả về `Page<T>`, Spring Data JPA cần thực hiện **2 queries**:
1. **Data query** — lấy records của trang hiện tại
2. **Count query** — đếm tổng records để tính `totalElements` / `totalPages`

Spring Data JPA tự động derive count query từ data query, nhưng khi có `JOIN FETCH`, nó **không thể tự tạo count query hợp lệ** vì `FETCH` vô nghĩa trong context đếm số lượng và gây lỗi runtime.

→ Phải khai báo `countQuery` tường minh, không có `FETCH`.

> **Lưu ý:** `JOIN FETCH` với `@ManyToOne` (single-valued) không gây ra vấn đề in-memory pagination. Vấn đề in-memory pagination chỉ xảy ra khi `JOIN FETCH` trên `@OneToMany` hoặc `@ManyToMany` (collection).

---

## Tóm tắt

```
Vấn đề gốc      : FetchType.LAZY + truy cập association trong loop → N+1 queries
Vấn đề phụ      : Implicit INNER JOIN loại bỏ transaction có FK = NULL
Nguyên nhân ẩn  : OSIV = true che giấu LazyInitializationException
Giải pháp       : LEFT JOIN FETCH trong @Query + tách countQuery
```
