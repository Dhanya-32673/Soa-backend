# DATABASE ARCHITECTURE & RELATIONAL SCHEMA SPECIFICATION

**Database Engine:** PostgreSQL 15 (Supabase Managed Cloud)  
**Host:** `aws-1-ap-northeast-2.pooler.supabase.com`  
**Port:** `5432`  
**Connection Protocol:** JDBC with SSL (`sslmode=require`)  

---

## 1. Entity-Relationship Model

```mermaid
erDiagram
    USERS ||--o{ LOANS : "issues"
    BOOKS ||--o{ LOANS : "borrowed_in"
    USERS ||--o{ FINES : "incurs"
    LOANS ||--o| FINES : "originates"

    USERS {
        bigint id PK
        varchar username UK
        varchar password
        varchar email UK
        varchar role
        int available_tokens
    }

    BOOKS {
        bigint book_id PK
        varchar title
        varchar author
        int available_copies
    }

    LOANS {
        bigint loan_id PK
        bigint user_id FK
        bigint book_id FK
        date issue_date
        date due_date
        date return_date
        varchar status
    }

    FINES {
        bigint fine_id PK
        bigint user_id FK
        bigint loan_id FK
        numeric amount
        varchar status
        date calculated_date
    }
```

---

## 2. Table Schemas & Constraints

### 1. `users` Table
| Column Name | Data Type | Constraints | Description |
|:---|:---|:---|:---|
| `id` | `BIGSERIAL` | `PRIMARY KEY` | Unique user identifier |
| `username` | `VARCHAR(100)` | `NOT NULL, UNIQUE` | Academic login handle |
| `password` | `VARCHAR(255)` | `NOT NULL` | BCrypt encrypted hash (strength 10) |
| `email` | `VARCHAR(150)` | `NOT NULL, UNIQUE` | University email |
| `role` | `VARCHAR(50)` | `NOT NULL` | Security role (`ROLE_STUDENT` or `ROLE_LIBRARIAN`) |
| `available_tokens`| `INT` | `DEFAULT 3, CHECK >= 0` | Remaining book checkout quota |

### 2. `books` Table
| Column Name | Data Type | Constraints | Description |
|:---|:---|:---|:---|
| `book_id` | `BIGSERIAL` | `PRIMARY KEY` | Central catalog identifier |
| `title` | `VARCHAR(255)` | `NOT NULL` | Academic title |
| `author` | `VARCHAR(255)` | `NOT NULL` | Author / Principal Investigator |
| `available_copies`| `INT` | `NOT NULL, CHECK >= 0` | Available physical volume count |

### 3. `loans` Table
| Column Name | Data Type | Constraints | Description |
|:---|:---|:---|:---|
| `loan_id` | `BIGSERIAL` | `PRIMARY KEY` | Unique transaction ID |
| `user_id` | `BIGINT` | `NOT NULL, REFERENCES users(id)` | Borrower ID |
| `book_id` | `BIGINT` | `NOT NULL, REFERENCES books(book_id)` | Catalog Book ID |
| `issue_date` | `DATE` | `NOT NULL` | Date when checkout was executed |
| `due_date` | `DATE` | `NOT NULL` | Scheduled return deadline (+14 days) |
| `return_date` | `DATE` | `NULL` | Actual check-in timestamp |
| `status` | `VARCHAR(30)` | `NOT NULL` | Status (`ISSUED`, `RETURNED`, `OVERDUE`) |

### 4. `fines` Table
| Column Name | Data Type | Constraints | Description |
|:---|:---|:---|:---|
| `fine_id` | `BIGSERIAL` | `PRIMARY KEY` | Fine record ID |
| `user_id` | `BIGINT` | `NOT NULL, REFERENCES users(id)` | Student ID |
| `loan_id` | `BIGINT` | `REFERENCES loans(loan_id)` | Originating overdue loan ID |
| `amount` | `NUMERIC(10,2)` | `NOT NULL, CHECK >= 0` | Accumulated penalty amount |
| `status` | `VARCHAR(30)` | `NOT NULL` | Payment status (`UNPAID`, `PAID`) |
| `calculated_date`| `DATE` | `NOT NULL` | Date of penalty computation |

---

## 3. Database Integrity & Protection Measures

- **No Destructive Drops:** `spring.jpa.hibernate.ddl-auto=update` is configured across all services so production tables and records are never deleted or recreated during restarts.
- **ACID Transactions:** Inter-service book checkout and returns use `@Transactional` annotations with connection rollbacks on network exceptions.
- **Connection Pooling:** Managed via HikariCP with connection validation and keep-alive queries enabled.
