# SYSTEM ARCHITECTURE & TOPOLOGY SPECIFICATION

**Platform:** Bibliotech Academic Resource & Circulation Management System  
**Pattern:** Dockerized Microservices Architecture with Spring Cloud Gateway, Netflix Eureka Discovery, PostgreSQL 15, and React 18 SPA

---

## 1. High-Level Architecture Diagram

```mermaid
flowchart TB
    User["Student / Faculty / Librarian Browser"] -->|HTTP :80| Frontend["React 18 + Vite 5 + Tailwind SPA (Nginx :80)"]
    Frontend -->|"/api/* Reverse Proxy"| Gateway["Spring Cloud API Gateway (:8080)"]

    subgraph Services["Docker Compose Internal Network (bibliotech-net)"]
        Gateway -->|"/auth/**"| Auth["Auth Service (:8081)"]
        Gateway -->|"/users/**"| UserSvc["User Service (:8082)"]
        Gateway -->|"/books/**"| Book["Book Service (:8083)"]
        Gateway -->|"/loans/** & /reservations/**"| Loan["Loan Service + Reservation Engine (:8084)"]
        Gateway -->|"/fines/**"| Fine["Fine Service (:8085)"]

        Loan -->|"RestTemplate (@LoadBalanced)"| Book
        Loan -->|"RestTemplate (@LoadBalanced)"| UserSvc

        Eureka["Netflix Eureka Discovery Server (:8761)"]
        Auth -.-> Eureka
        UserSvc -.-> Eureka
        Book -.-> Eureka
        Loan -.-> Eureka
        Fine -.-> Eureka
        Gateway -.-> Eureka
    end

    Auth --> DB[("PostgreSQL 15 (:5432, pgdata volume)")]
    UserSvc --> DB
    Book --> DB
    Loan --> DB
    Fine --> DB
```

---

## 2. Reservation Ownership Architectural Decision

Reservation queue management (`book_reservations`, `book_queue_locks`, `reservation_notifications`) is implemented inside **`LoanService` (:8084)** rather than a separate microservice because:
- **Transactional Coupling with Circulation Return:** Returning a loan (`LoanService.returnBook`) and assigning the freed copy (`ReservationService.assignReturnedBookToNextReservation`) execute under a shared transaction boundary and per-book concurrency lock (`BookConcurrencyCoordinator`), preventing race conditions where another user borrows a returned copy before the top reservation claims it.
- **Shared Orchestration Dependencies:** `LoanService` already maintains load-balanced inter-service clients (`BookCatalogClient` -> `bookservice` / `userservice`), JWT forwarding (`RestTemplateConfig`), and Spring Scheduling (`@EnableScheduling` for `ReservationExpiryScheduler`).
- **Gateway Routing:** `apigateway` declares explicit `reservation-service` route `Path=/reservations/**` forwarding to `${LOAN_SERVICE_URI}` (`http://loanservice:8084`), keeping clean API separation at the gateway edge.

---

## 3. Component Directory & Responsibilities

### 1. Eureka Server (`eurekaserver` — Port 8761)
Centralized service discovery registry where all Spring Boot microservices register heartbeats.

### 2. API Gateway (`apigateway` — Port 8080)
Reactive Spring Cloud Gateway handling global CORS and path-based routing for `/auth/**`, `/users/**`, `/books/**`, `/loans/**`, `/reservations/**`, and `/fines/**`.

### 3. Auth Service (`auth-service` — Port 8081)
Issues HS256 JWT tokens with `userId`, `username`, and `role` (`STUDENT`, `FACULTY`, `LIBRARIAN`) claims using BCrypt password verification.

### 4. User Service (`UserService` — Port 8082)
Maintains member directory records (`users`) accessible to borrowers (self/lookup) and librarians (full CRUD).

### 5. Book Service (`bookservice` — Port 8083)
Catalog CRUD + transactional inventory control (`borrowBook`, `returnBook`) safeguarded with `PESSIMISTIC_WRITE` row locks (`BookRepository.findByIdForUpdate`).

### 6. Loan & Reservation Service (`LoanService` — Port 8084)
- **Loan Management:** 14-day checkout, active loan lookup, due-date calculation, return processing, overdue detection.
- **Reservation Queue Engine:**
  - `BookConcurrencyCoordinator`: Combines fair per-book `ReentrantLock` with DB row-level `PESSIMISTIC_WRITE` lock on `book_queue_locks`.
  - `ReservationService`: Enforces priority queueing (`FACULTY` > `STUDENT`, FIFO within tier), return-triggered `READY_FOR_PICKUP` hold assignment (keeping public `availableCopies == 0`), owner-verified pickup conversion into a `Loan`, dynamic position recalculation on cancellation, and expired-hold cascade reassignment.
  - `ReservationExpiryScheduler`: Periodic `@Scheduled(cron = "0 */5 * * * ?")` expiry sweep using `JwtUtil.generateInternalServiceToken()` when calling `BookService` outside an HTTP request context.

### 7. Fine Service (`fine-service` — Port 8085)
Computes overdue penalties (₹5.00/day past 14-day grace period) and supports librarian payment settlement.

---

## 4. Concurrency & Security Invariants

1. **Double-Assign Prevention:** `uq_reservation_assigned_loan` partial unique index prevents returning the same loan twice from assigning two reservations.
2. **Duplicate Queue Prevention:** `uq_active_reservation_user_book` partial unique index guarantees one active reservation per `(user_id, book_id)`.
3. **JWT Principal Enforcement:** Reservation endpoints extract authenticated `userId` and `role` directly from verified JWT `UserPrincipal` claims (`ReservationController`), preventing client-side impersonation.
