# REST API SPECIFICATION & CONTRACT DOCUMENTATION

**Gateway Base URL:** `https://apigateway-2hq4.onrender.com`  
**Authorization:** Header `Authorization: Bearer <JWT_TOKEN>` (Required for all protected endpoints)  

---

## 1. Authentication Service (`/auth/**`)

### `POST /auth/register`
- **Access:** Public
- **Description:** Registers a new user account.
- **Request Body:**
```json
{
  "username": "student_dhanya",
  "password": "Password123!",
  "email": "dhanya@klu.ac.in",
  "role": "STUDENT"
}
```
- **Responses:**
  - `201 Created`: `{"message": "User registered successfully"}`
  - `400 Bad Request`: `{"error": "Username or email already exists"}`

### `POST /auth/login`
- **Access:** Public
- **Description:** Authenticates user and returns JWT.
- **Request Body:**
```json
{
  "username": "student_dhanya",
  "password": "Password123!"
}
```
- **Responses:**
  - `200 OK`:
```json
{
  "token": "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9...",
  "username": "student_dhanya",
  "role": "ROLE_STUDENT"
}
```
  - `401 Unauthorized`: `{"error": "Invalid credentials"}`

---

## 2. Book Service (`/books/**`)

### `GET /books`
- **Access:** Public / Authenticated
- **Description:** Returns all academic books in the catalog.
- **Responses:**
  - `200 OK`:
```json
[
  {
    "bookId": 1,
    "title": "Introduction to Algorithms",
    "author": "Thomas H. Cormen",
    "availableCopies": 4
  }
]
```

### `GET /books/{id}`
- **Access:** Authenticated
- **Responses:**
  - `200 OK`: Book object
  - `404 Not Found`: `{"error": "Book not found"}`

### `POST /books`
- **Access:** Protected (`ROLE_LIBRARIAN`)
- **Description:** Adds a new book to the catalog.
- **Request Body:**
```json
{
  "title": "Quantum Computing Essentials",
  "author": "Nielsen & Chuang",
  "availableCopies": 5
}
```
- **Responses:**
  - `201 Created`: Created book object
  - `400 Bad Request`: Validation failure message

### `PUT /books/{id}`
- **Access:** Protected (`ROLE_LIBRARIAN`)
- **Description:** Updates book details and available inventory.
- **Request Body:**
```json
{
  "title": "Quantum Computing Essentials (2nd Ed)",
  "author": "Nielsen & Chuang",
  "availableCopies": 8
}
```
- **Responses:**
  - `200 OK`: Updated book object
  - `404 Not Found`: Book not found

### `DELETE /books/{id}`
- **Access:** Protected (`ROLE_LIBRARIAN`)
- **Description:** Deletes a book record from catalog.
- **Responses:**
  - `200 OK`: `{"message": "Book deleted successfully"}`
  - `404 Not Found`: Book not found

### `PUT /books/{id}/borrow`
- **Access:** Internal / Service
- **Description:** Decrements available copies by 1.
- **Responses:**
  - `200 OK`: Updated book object
  - `400 Bad Request`: "No copies available"

### `PUT /books/{id}/return`
- **Access:** Internal / Service
- **Description:** Increments available copies by 1.
- **Responses:**
  - `200 OK`: Updated book object

---

## 3. Loan Circulation Service (`/loans/**`)

### `GET /loans`
- **Access:** Protected (`ROLE_LIBRARIAN`)
- **Description:** Retrieves all circulation loan records across the campus.

### `GET /loans/user/{userId}`
- **Access:** Protected (`ROLE_STUDENT`, `ROLE_LIBRARIAN`)
- **Description:** Retrieves all loan records belonging to the specified student.

### `POST /loans`
- **Access:** Protected (`ROLE_STUDENT`, `ROLE_LIBRARIAN`)
- **Description:** Initiates a new book checkout.
- **Request Body:**
```json
{
  "userId": 5,
  "bookId": 1
}
```
- **Responses:**
  - `201 Created`:
```json
{
  "loanId": 101,
  "userId": 5,
  "bookId": 1,
  "issueDate": "2026-11-29",
  "dueDate": "2026-12-13",
  "returnDate": null,
  "status": "ISSUED"
}
```
  - `400 Bad Request`: "Book out of stock" or "Borrowing limit reached"

### `PUT /loans/{id}/return`
- **Access:** Protected (`ROLE_STUDENT`, `ROLE_LIBRARIAN`)
- **Description:** Marks a borrowed book as returned.
- **Responses:**
  - `200 OK`: Updated loan object with `status: "RETURNED"`

---

## 4. Fine Management Service (`/fines/**`)

### `GET /fines`
- **Access:** Protected (`ROLE_LIBRARIAN`)
- **Description:** Lists all overdue fines and penalty records.

### `GET /fines/user/{userId}`
- **Access:** Protected (`ROLE_STUDENT`, `ROLE_LIBRARIAN`)
- **Description:** Lists fines accrued by specific student.

### `PUT /fines/{id}/pay`
- **Access:** Protected (`ROLE_LIBRARIAN`)
- **Description:** Marks an overdue fine as settled and paid.
- **Responses:**
  - `200 OK`: Updated fine record with `status: "PAID"`
