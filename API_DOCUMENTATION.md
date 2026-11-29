# REST API SPECIFICATION & CONTRACT DOCUMENTATION

**Production Entrypoint (via Frontend Nginx Proxy):** `http://16.4.189.78/api`  
**Direct API Gateway (Internal/Local):** `http://localhost:8080`  
**Authorization:** Header `Authorization: Bearer <JWT_TOKEN>` (Required for all protected endpoints)

---

## 1. Authentication Service (`/auth/**`)

### `POST /auth/register`
- **Access:** Public
- **Description:** Registers a new user account (`STUDENT`, `FACULTY`, or `LIBRARIAN`).
- **Request Body:**
```json
{
  "username": "faculty_dr_sharma",
  "password": "Password123!",
  "email": "sharma@klu.ac.in",
  "role": "FACULTY"
}
```
- **Responses:**
  - `201 Created`: `{"message": "User registered successfully", "userId": 12, "username": "faculty_dr_sharma", "role": "FACULTY"}`
  - `400 Bad Request`: Validation / duplicate username or email error

### `POST /auth/login`
- **Access:** Public
- **Description:** Authenticates user credentials and issues signed HS256 JWT containing `userId` and `role` claims.
- **Request Body:**
```json
{
  "username": "faculty_dr_sharma",
  "password": "Password123!"
}
```
- **Responses:**
  - `200 OK`:
```json
{
  "token": "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9...",
  "userId": 12,
  "username": "faculty_dr_sharma",
  "role": "FACULTY"
}
```
  - `401 Unauthorized`: Invalid credentials

---

## 2. Book Service (`/books/**`)

### `GET /books`
- **Access:** Authenticated (`STUDENT`, `FACULTY`, `LIBRARIAN`)
- **Description:** Returns all academic books in the catalog.

### `GET /books/{id}`
- **Access:** Authenticated (`STUDENT`, `FACULTY`, `LIBRARIAN`)
- **Description:** Fetches book details by ID.

### `POST /books`, `PUT /books/{id}`, `DELETE /books/{id}`
- **Access:** Protected (`LIBRARIAN` only)
- **Description:** Catalog inventory management CRUD.

### `PUT /books/{id}/borrow` & `PUT /books/{id}/return`
- **Access:** Internal / Authenticated circulation workflow
- **Description:** `@Transactional` copy decrement/increment protected by `PESSIMISTIC_WRITE` row lock in PostgreSQL (`BookRepository.findByIdForUpdate`).

---

## 3. Loan Circulation Service (`/loans/**`)

### `GET /loans`
- **Access:** Protected (`LIBRARIAN`)
- **Description:** Retrieves all circulation loan records across the campus.

### `GET /loans/user/{userId}`
- **Access:** Protected (`STUDENT`, `FACULTY`, `LIBRARIAN`)
- **Description:** Retrieves all loan records belonging to the specified user.

### `POST /loans`
- **Access:** Protected (`STUDENT`, `FACULTY`, `LIBRARIAN`)
- **Description:** Initiates a new 14-day book checkout (`availableCopies > 0` required).

### `PUT /loans/{id}/return`
- **Access:** Protected (`STUDENT`, `FACULTY`, `LIBRARIAN`)
- **Description:** Marks an active `BORROWED`/`OVERDUE` loan as `RETURNED`, calculates any overdue fine, and automatically invokes `ReservationService.assignReturnedBookToNextReservation(...)`:
  - If a `WAITING` reservation exists for `bookId`: holds the copy (`availableCopies` remains `0`), assigns the top `FACULTY`-prioritized FIFO reservation to `READY_FOR_PICKUP` (+48h expiry), records `assignedLoanId`, and creates a `READY_FOR_PICKUP` notification.
  - Otherwise: restores catalog inventory (`PUT /books/{id}/return`).

---

## 4. Fine Management Service (`/fines/**`)

### `GET /fines`, `GET /fines/user/{userId}`
- **Access:** Protected (`STUDENT`, `FACULTY`, `LIBRARIAN`)
- **Description:** Lists overdue fines and penalty records (`RATE = ₹5.00/day` beyond 14-day period).

### `PUT /fines/{id}/pay`
- **Access:** Protected (`LIBRARIAN`)
- **Description:** Reconciles a fine as `PAID`.

---

## 5. Book Reservation Queue Endpoints (`/reservations/**`)

Routed by Spring Cloud API Gateway (`id=reservation-service`, `Path=/reservations/**`) to **`loanservice` (Port 8084)**.

### `POST /reservations/{bookId}`
- **Access:** Protected (`STUDENT`, `FACULTY`, `LIBRARIAN`)
- **Description:** Places caller into the book's priority reservation queue (`FACULTY` priority for `FACULTY` callers; `STUDENT` priority otherwise).
- **Guards:**
  - `availableCopies == 0` required (`409 Conflict` if copies available to borrow directly)
  - Caller cannot already hold an active reservation (`WAITING` or `READY_FOR_PICKUP`) for the same book (`409 Conflict`)
  - Caller cannot already hold an active `BORROWED` loan on the same book (`409 Conflict`)
- **Responses:**
  - `201 Created`: `ReservationResponse` JSON with `reservationNumber`, `priority`, `status: "WAITING"`, live `queuePosition`, `totalWaitingInQueue`.

### `GET /reservations/my`
- **Access:** Protected (`STUDENT`, `FACULTY`, `LIBRARIAN`)
- **Description:** Returns caller's reservations ordered cleanly with calculated live queue positions.

### `GET /reservations/summary`
- **Access:** Authenticated
- **Description:** Returns compact map `{ "<bookId>": <waitingCount> }` used by the catalog UI to render waitlist counters.

### `GET /reservations/book/{bookId}/queue`
- **Access:** Authenticated
- **Description:** Returns `BookQueueResponse` containing the book's current `READY_FOR_PICKUP` assignee (if any) plus the ordered `WAITING` queue (`FACULTY` first, FIFO within tier).

### `GET /reservations/{reservationId}`
- **Access:** Owner or `LIBRARIAN` (`403 Forbidden` otherwise)
- **Description:** Returns single `ReservationResponse` with live queue position.

### `DELETE /reservations/{reservationId}`
- **Access:** Owner or `LIBRARIAN`
- **Description:** Cancels a `WAITING` or `READY_FOR_PICKUP` reservation (`CANCELLED`), recalculates waiting queue positions, and if an assigned hold (`READY_FOR_PICKUP`) was cancelled, immediately reassigns the copy to the next waiting borrower or restores catalog inventory.

### `POST /reservations/{reservationId}/pickup`
- **Access:** Reservation Owner (`403 Forbidden` for other users)
- **Description:** Collects an assigned `READY_FOR_PICKUP` copy before `expiryDate`, issuing a new `Loan` record (`completedLoanId`), marking the reservation `COMPLETED`, and marking the pickup notification read.
- **Error Responses:**
  - `403 Forbidden`: Caller does not own reservation
  - `409 Conflict`: Reservation is not in `READY_FOR_PICKUP` state
  - `410 Gone`: Pickup deadline elapsed (auto-triggers expiry & next reassignment)

### `GET /reservations/notifications/my` & `PUT /reservations/notifications/{notificationId}/read`
- **Access:** Authenticated Owner
- **Description:** Lists persistent reservation notifications (`READY_FOR_PICKUP`, `EXPIRED`) and marks notifications as read.

### `GET /reservations/admin/all`, `GET /reservations/admin/waiting`, `POST /reservations/admin/process-expired`
- **Access:** Protected (`LIBRARIAN` only — `403 Forbidden` for `STUDENT`/`FACULTY`)
- **Description:** Librarian reservation oversight table with optional `status`, `bookId`, and `query` filters, waiting queue list, and manual trigger for expired pickup sweep.
