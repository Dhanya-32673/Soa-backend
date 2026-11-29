# DATABASE ARCHITECTURE & RELATIONAL SCHEMA SPECIFICATION

**Database Engine:** PostgreSQL 15 (`postgres:15-alpine`)  
**Docker Container:** `bibliotech-postgres` (`pgdata` persistent named volume, port `5432`)  
**Migration Script:** `backend/database/migrations/V2__book_reservation_queue.sql`

---

## 1. Entity-Relationship Model

```mermaid
erDiagram
    AUTH_USERS {
        bigint user_id PK
        varchar username UK
        varchar password
        varchar email UK
        varchar role
    }

    USERS {
        bigint user_id PK
        varchar name
        varchar email
        varchar membership_type
    }

    BOOKS {
        bigint book_id PK
        varchar title
        varchar author
        int available_copies
    }

    LOANS {
        bigint loan_id PK
        bigint user_id
        bigint book_id
        date issue_date
        date due_date
        date return_date
        varchar status
    }

    FINES {
        bigint fine_id PK
        bigint rental_id
        numeric fine_amount
        varchar status
        date fine_date
    }

    BOOK_QUEUE_LOCKS {
        bigint book_id PK
        timestamp updated_at
    }

    BOOK_RESERVATIONS {
        bigint id PK
        varchar reservation_number UK
        bigint book_id
        varchar book_title
        varchar book_author
        bigint user_id
        varchar username
        timestamp reservation_date
        int queue_position
        varchar priority
        varchar status
        timestamp assigned_date
        timestamp expiry_date
        varchar notification_status
        bigint assigned_loan_id
        bigint completed_loan_id
        timestamp created_at
        timestamp updated_at
    }

    RESERVATION_NOTIFICATIONS {
        bigint id PK
        bigint user_id
        bigint reservation_id FK
        bigint book_id
        varchar book_title
        varchar notification_type
        text message
        timestamp pickup_deadline
        boolean is_read
        timestamp created_at
    }

    BOOK_RESERVATIONS ||--o{ RESERVATION_NOTIFICATIONS : "triggers"
    BOOK_QUEUE_LOCKS ||--o{ BOOK_RESERVATIONS : "serializes_queue"
    BOOKS ||--o{ LOANS : "borrowed_in"
    BOOKS ||--o{ BOOK_RESERVATIONS : "reserved_for"
```

---

## 2. Updated & New Schemas (`V2__book_reservation_queue.sql`)

### 1. `auth_users` Role Constraint Extension
`auth_users_role_check` permits:
- `'STUDENT'`
- `'FACULTY'` *(added in V2 for priority reservation queue tiering)*
- `'LIBRARIAN'`

### 2. `book_queue_locks` Table
| Column Name | Data Type | Constraints | Description |
|---|---|---|---|
| `book_id` | `BIGINT` | `PRIMARY KEY` | Target book locked via `PESSIMISTIC_WRITE` during queue/return mutations |
| `updated_at` | `TIMESTAMP` | `NOT NULL DEFAULT CURRENT_TIMESTAMP` | Last lock acquisition timestamp |

### 3. `book_reservations` Table
| Column Name | Data Type | Constraints | Description |
|---|---|---|---|
| `id` | `BIGSERIAL` | `PRIMARY KEY` | Internal reservation ID |
| `reservation_number` | `VARCHAR(64)` | `NOT NULL UNIQUE` | Human-readable code (`RES-yyyyMMdd-XXXXXX`) |
| `book_id` | `BIGINT` | `NOT NULL` | Referenced catalog book ID |
| `book_title` | `VARCHAR(255)` | `NULL` | Cached catalog title |
| `book_author` | `VARCHAR(255)` | `NULL` | Cached author |
| `user_id` | `BIGINT` | `NOT NULL` | Borrower user ID from JWT |
| `username` | `VARCHAR(100)` | `NULL` | Borrower username |
| `reservation_date` | `TIMESTAMP` | `NOT NULL DEFAULT CURRENT_TIMESTAMP` | Queue entry timestamp |
| `queue_position` | `INTEGER` | `NULL` | Current rank among active `WAITING` requests (`1..N`) |
| `priority` | `VARCHAR(32)` | `NOT NULL CHECK IN ('FACULTY','STUDENT')` | Derived strictly from authenticated user role |
| `status` | `VARCHAR(32)` | `NOT NULL CHECK IN ('WAITING','READY_FOR_PICKUP','COMPLETED','CANCELLED','EXPIRED')` | Lifecycle state |
| `assigned_date` | `TIMESTAMP` | `NULL` | Timestamp when returned copy was assigned |
| `expiry_date` | `TIMESTAMP` | `NULL` | 48-hour hold pickup deadline |
| `notification_status` | `VARCHAR(32)` | `NOT NULL DEFAULT 'NONE'` | `NONE`, `SENT`, or `READ` |
| `assigned_loan_id` | `BIGINT` | `NULL` | Returned loan ID that triggered hold assignment |
| `completed_loan_id` | `BIGINT` | `NULL` | Created checkout loan ID upon pickup |
| `created_at` | `TIMESTAMP` | `NOT NULL` | Creation timestamp (FIFO tie-breaker) |
| `updated_at` | `TIMESTAMP` | `NOT NULL` | Last modification timestamp |

#### Indexes & Partial Unique Constraints
- `uq_active_reservation_user_book`: `UNIQUE (user_id, book_id) WHERE status IN ('WAITING', 'READY_FOR_PICKUP')`
- `uq_reservation_assigned_loan`: `UNIQUE (assigned_loan_id) WHERE assigned_loan_id IS NOT NULL`
- `idx_res_book_status_priority_created`: `(book_id, status, priority, created_at, id)` *(Priority + FIFO ordering)*
- `idx_res_user_status`: `(user_id, status)`
- `idx_res_expiry`: `(status, expiry_date)`

### 4. `reservation_notifications` Table
| Column Name | Data Type | Constraints | Description |
|---|---|---|---|
| `id` | `BIGSERIAL` | `PRIMARY KEY` | Notification identifier |
| `user_id` | `BIGINT` | `NOT NULL` | Target borrower ID |
| `reservation_id` | `BIGINT` | `NOT NULL REFERENCES book_reservations(id) ON DELETE CASCADE` | Originating reservation |
| `book_id` | `BIGINT` | `NOT NULL` | Catalog book ID |
| `book_title` | `VARCHAR(255)` | `NOT NULL` | Book title |
| `notification_type` | `VARCHAR(32)` | `NOT NULL` | `READY_FOR_PICKUP` or `EXPIRED` |
| `message` | `TEXT` | `NOT NULL` | In-app notification alert text |
| `pickup_deadline` | `TIMESTAMP` | `NULL` | Hold expiration timestamp |
| `is_read` | `BOOLEAN` | `NOT NULL DEFAULT FALSE` | Unread badge state |
| `created_at` | `TIMESTAMP` | `NOT NULL DEFAULT CURRENT_TIMESTAMP` | Notification creation time |

- Unique index `uq_notification_res_type`: `(reservation_id, notification_type)` ensures at most one notification per reservation transition event.
