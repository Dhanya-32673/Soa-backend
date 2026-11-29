# BIBLIOTECH – ACADEMIC RESOURCE & CIRCULATION PLATFORM

Enterprise-grade academic library circulation and **Book Reservation Queue Management Platform** powered by Spring Boot 3 microservices, Netflix Eureka, Spring Cloud Gateway, PostgreSQL 15, React 18, Tailwind CSS, Nginx, Docker Compose, and AWS EC2.

---

## 1. Platform Architecture & Service Topology

```mermaid
flowchart TD
    Client["Academic User Browser (Student / Faculty / Librarian)"] -->|HTTP Port 80| Nginx["Frontend Container (Nginx + React 18 / Vite 5)"]
    Nginx -->|"/api/* Reverse Proxy"| Gateway["Spring Cloud API Gateway (Port 8080)"]

    Gateway -->|"/auth/**"| Auth["Auth Service (Port 8081)"]
    Gateway -->|"/users/**"| User["User Service (Port 8082)"]
    Gateway -->|"/books/**"| Book["Book Service (Port 8083)"]
    Gateway -->|"/loans/** & /reservations/**"| Loan["Loan Service & Reservation Engine (Port 8084)"]
    Gateway -->|"/fines/**"| Fine["Fine Service (Port 8085)"]

    Loan -->|"Inter-service @LoadBalanced HTTP"| Book
    Loan -->|"Inter-service @LoadBalanced HTTP"| User

    Auth -.->|Registers & Discovers| Eureka["Netflix Eureka Registry (Port 8761)"]
    User -.->|Registers & Discovers| Eureka
    Book -.->|Registers & Discovers| Eureka
    Loan -.->|Registers & Discovers| Eureka
    Fine -.->|Registers & Discovers| Eureka
    Gateway -.->|Resolves Routes| Eureka

    Auth --> PG[("PostgreSQL 15 (Port 5432)")]
    User --> PG
    Book --> PG
    Loan --> PG
    Fine --> PG
```

### Why Reservation Management Lives Inside `LoanService`
After inspecting all microservices (`auth-service`, `UserService`, `bookservice`, `LoanService`, `fine-service`), Book Reservation Queue Management is owned directly inside **`LoanService` (Port 8084)** because:
1. **`LoanService` owns the circulation lifecycle (`loans`)**, `RestTemplate`/`RestClient` integrations with `bookservice` and `userservice`, and `@EnableScheduling` background workers.
2. **Atomic return-to-reservation handoff:** Returning a book executes inside a single transactional + pessimistic-locked flow with `BookConcurrencyCoordinator` and `book_queue_locks`, preventing race conditions or inventory leaks without distributed two-phase commits.
3. **Host resource efficiency:** Keeps the single-node EC2 Docker footprint lean (9 containers instead of spawning another JVM container).

---

## 2. Service Ports & URLs

| Component | Container Name | Internal Port | Notes |
|---|---|---|---|
| **Frontend (React + Nginx)** | `bibliotech-frontend` | `80` | Public entrypoint & `/api` proxy (`http://16.4.189.78`) |
| **API Gateway** | `bibliotech-apigateway` | `8080` | Routes `/auth/**`, `/users/**`, `/books/**`, `/loans/**`, `/reservations/**`, `/fines/**` |
| **Eureka Discovery** | `bibliotech-eurekaserver` | `8761` | Service registry (`127.0.0.1:8761` on host) |
| **Auth Service** | `bibliotech-auth-service` | `8081` | JWT issuance, BCrypt, roles (`STUDENT`, `FACULTY`, `LIBRARIAN`) |
| **User Service** | `bibliotech-userservice` | `8082` | Academic user profiles & directory |
| **Book Service** | `bibliotech-bookservice` | `8083` | Catalog CRUD & pessimistic-locked copy borrow/return |
| **Loan & Reservation Service** | `bibliotech-loanservice` | `8084` | Circulation loans, priority queues, hold expiry scheduler, notifications |
| **Fine Service** | `bibliotech-fine-service` | `8085` | Overdue penalty calculation & settlement ledger |
| **PostgreSQL 15** | `bibliotech-postgres` | `5432` | Persistent Docker volume `pgdata` |

---

## 3. Book Reservation Queue Business Rules

1. **Unavailable Books Only:** Borrowers can reserve only books with `availableCopies == 0`. Requesting a reservation when copies are in stock returns `409 Conflict`.
2. **One Active Hold per User per Book:** Enforced in both service logic and partial unique DB index `uq_active_reservation_user_book` on `(user_id, book_id) WHERE status IN ('WAITING', 'READY_FOR_PICKUP')`.
3. **Priority + FIFO Ordering:**
   - **Priority Tiers:** `FACULTY` ahead of `STUDENT`.
   - **Ordering Within Tier:** Strict FIFO by `created_at ASC, id ASC`.
   - Dynamically assigns `FACULTY` requests ahead of waiting `STUDENT` entries while recalculating `queuePosition` across the active queue.
4. **Atomic Return Auto-Assignment (No Bypass Stealing):**
   - When `PUT /loans/{id}/return` completes and `WAITING` reservations exist:
     - The returned book is **NOT** returned to public `availableCopies` (`availableCopies` remains `0`).
     - The top `WAITING` reservation transitions to `READY_FOR_PICKUP` with `assignedDate`, `expiryDate = assignedDate + 48 hours` (`reservation.pickup-expiry-hours=48`), `assignedLoanId` (guarded by `uq_reservation_assigned_loan` for idempotency), and `notificationStatus = SENT`.
     - A persistent `reservation_notifications` record is created (`READY_FOR_PICKUP`).
   - Only when no `WAITING` reservation exists does return increment public catalog `availableCopies`.
5. **Reserved Copy Pickup (`POST /reservations/{id}/pickup`):**
   - Validates caller ownership, checks status is `READY_FOR_PICKUP` and deadline has not elapsed (`410 Gone` if expired), issues the formal `Loan` without decrementation from `0`, sets reservation status to `COMPLETED`, and links `completedLoanId`.
6. **48-Hour Expiry & Automatic Reassignment:**
   - Scheduled every 5 minutes (`reservation.expiry-check-cron=0 */5 * * * ?`) and triggerable on demand by Librarians (`POST /reservations/admin/process-expired`).
   - Expired `READY_FOR_PICKUP` reservations transition to `EXPIRED`, emit an `EXPIRED` notification, and immediately assign the held copy to the next waiting borrower — or release `availableCopies` back to the catalog (`PUT /books/{id}/return`) if the queue is empty.
7. **Cancellation Reordering (`DELETE /reservations/{id}`):**
   - Owners or Librarians can cancel `WAITING` or `READY_FOR_PICKUP` reservations. Cancelling an assigned `READY_FOR_PICKUP` hold immediately cascades to the next waiting borrower or restores catalog stock.

---

## 4. Database Schema Highlights (`V2__book_reservation_queue.sql`)

Non-destructive, idempotent SQL migration located at `backend/database/migrations/V2__book_reservation_queue.sql`:
- Updates `auth_users_role_check` to permit `STUDENT`, `FACULTY`, `LIBRARIAN`.
- Creates `book_queue_locks` (`book_id PK`) for serialized per-book DB row locking.
- Creates `book_reservations` (`id`, `reservation_number`, `book_id`, `book_title`, `book_author`, `user_id`, `username`, `reservation_date`, `queue_position`, `priority`, `status`, `assigned_date`, `expiry_date`, `notification_status`, `assigned_loan_id`, `completed_loan_id`, `created_at`, `updated_at`).
- Creates `reservation_notifications` (`id`, `user_id`, `reservation_id`, `book_id`, `book_title`, `notification_type`, `message`, `pickup_deadline`, `is_read`, `created_at`).

---

## 5. Reservation REST API Summary

All endpoints are served via API Gateway (`/api/reservations/**` from the frontend or `/reservations/**` at gateway port `8080`):

| Method | Path | Role Access | Description |
|---|---|---|---|
| `POST` | `/reservations/{bookId}` | `STUDENT`, `FACULTY`, `LIBRARIAN` | Join reservation queue for an unavailable book (`availableCopies == 0`) |
| `GET` | `/reservations/my` | `STUDENT`, `FACULTY`, `LIBRARIAN` | List caller's reservations & live queue positions |
| `GET` | `/reservations/summary` | Authenticated | Map of `{ bookId: waitingCount }` for catalog badges |
| `GET` | `/reservations/book/{bookId}/queue` | Authenticated | Live ordered waiting queue + current ready hold for a book |
| `GET` | `/reservations/{reservationId}` | Owner / `LIBRARIAN` | Retrieve single reservation details |
| `DELETE` | `/reservations/{reservationId}` | Owner / `LIBRARIAN` | Cancel reservation & trigger queue rebalance / reassignment |
| `POST` | `/reservations/{reservationId}/pickup` | Owner | Convert `READY_FOR_PICKUP` reservation into a `Loan` |
| `GET` | `/reservations/notifications/my` | Authenticated | Fetch persistent in-app reservation notifications |
| `PUT` | `/reservations/notifications/{id}/read` | Owner | Mark notification as read |
| `GET` | `/reservations/admin/all` | `LIBRARIAN` | Full reservation audit view (`?status=&bookId=&query=`) |
| `GET` | `/reservations/admin/waiting` | `LIBRARIAN` | Active `WAITING` & `READY_FOR_PICKUP` reservations |
| `POST` | `/reservations/admin/process-expired` | `LIBRARIAN` | Manually execute hold-expiry sweep & cascade |

---

## 6. Deployment & Operations

### Local Development
```bash
# Backend Maven unit + integration tests (per service, e.g. LoanService)
cd backend/LoanService
mvn test

# Frontend development & production build
cd frontend
npm install
npm run dev
npm run build
```

### Safe EC2 Docker Compose Update (Zero Data Loss)
Never run `docker compose down -v` in production. Always back up PostgreSQL first:
```bash
# 1. Backup PostgreSQL before changes
docker exec bibliotech-postgres pg_dump -U postgres bibliotech > backup_pre_deploy.sql

# 2. Apply idempotent V2 SQL migration
docker exec -i bibliotech-postgres psql -U postgres -d bibliotech < backend/database/migrations/V2__book_reservation_queue.sql

# 3. Rebuild and roll containers safely without deleting pgdata volume
docker compose up -d --build auth-service userservice bookservice loanservice fine-service apigateway frontend
```

---

## 7. 10-Step Faculty Demonstration Scenario

1. **Sign In & Inventory Check:** Log in as Librarian (`librarian1`), open **Book Catalog** (`Manage Books`), verify a single-copy academic title has `availableCopies = 1` (or checkout existing copies until `0` copies remain).
2. **Checkout Last Available Copy:** Log in as Borrower A (or use Librarian **New Borrow Transaction**), borrow the last copy so catalog availability shows **`0 Copies Left`** and UI actions dynamically flip from **Borrow Book** to **Reserve Book**.
3. **Student 1 Joins Queue (`#1`):** Log in as Student 1 (`student1`), click **Reserve Book** on that title. Observe `RESERVATION CREATED` with status `WAITING`, priority `STUDENT`, and **`#1 in Queue`**.
4. **Student 2 Joins Queue (`#2` FIFO):** Log in as Student 2 (`student2`), reserve the same book. Click **Queue** to inspect the live queue modal showing Student 1 at `#1` and Student 2 at `#2`.
5. **Faculty Preemption (`#1` Priority):** Register/Sign in with a `FACULTY` account via `/register` (selecting **Faculty** role — priority queue enabled) and reserve the same book. Re-open the **Queue** modal: Faculty jumps cleanly to **`#1`**, Student 1 shifts to **`#2`**, and Student 2 shifts to **`#3`**.
6. **Duplicate Guard Check:** Attempt to click **Reserve** again with the same Faculty account — system blocks duplicates with a clear conflict message (`Already have an active reservation`).
7. **Borrower Returns Book -> Auto-Assignment:** Return the active checkout from Step 2. Observe that public `availableCopies` stays `0` (preventing catalog steal), while Faculty's reservation automatically transitions to **`READY_FOR_PICKUP`** with a 48-hour expiry countdown, and an unread **Navbar Bell Notification** + **Dashboard Pickup Banner** appear.
8. **Security Verification:** Log in as Student 1 or Student 2 — neither can borrow the book directly nor collect Faculty's assigned reservation (`403 Forbidden` enforced server-side).
9. **Reserved Pickup Flow:** Log back in as Faculty, click **Collect Book** on Dashboard or **My Reservations** (`/reservations`). A formal `Loan` is issued cleanly and the reservation transitions to **`COMPLETED`**.
10. **Cancellation & Librarian Oversight:** Log in as Student 2, cancel reservation `#2` -> waiting count decrements; then log in as Librarian (`/admin/reservations`) to inspect system-wide KPIs (`Waiting`, `Ready Pickup`, `Completed`, `Expired`) and click **Process Expired** to test scheduled expiry sweep.

---

## 8. Documentation Index

- [System Architecture](ARCHITECTURE.md)
- [REST API Documentation](API_DOCUMENTATION.md)
- [Database Schema & ERD](DATABASE_DOCUMENTATION.md)
- [Testing & Quality Reports](backend/TESTING_REPORT.md)
- [Deployment Guide](DEPLOYMENT_GUIDE.md)
