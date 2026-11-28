# ACADEMIC VIVA & TECHNICAL DEFENSE PREPARATION GUIDE

This guide prepares the project team for all technical defense questions across Review 1, Review 2, and Final Review.

---

### Q1: Why did you choose a Microservices Architecture over a Monolith?
**Answer:**  
In an academic library system, different modules have vastly different scaling and availability characteristics:
1. **Catalog Browsing & Search (Book Service)** receives high read traffic from students.
2. **Checkout & Circulation (Loan Service)** is transactional and write-heavy.
3. **Authentication & Identity (Auth & User Services)** must remain highly secure and isolated.
With microservices, a failure or deployment in Book Service does not bring down student authentication or loan returns. Each service maintains its own lifecycle and can be scaled independently.

---

### Q2: How does Service Discovery work with Netflix Eureka in your project?
**Answer:**  
1. When any microservice boots up (e.g., Book Service), its Eureka Client sends a registration HTTP request to the Eureka Server (`https://eurekaserver-ljtq.onrender.com/eureka/`) publishing its virtual service ID (`BOOKSERVICE`), hostname, and port.
2. Every 30 seconds, clients send a heartbeat renew ping.
3. When the API Gateway receives a request for `/books/**`, it queries its local cached Eureka registry for healthy instances of `BOOKSERVICE`, selects an active instance via client-side load balancing, and proxies the request.

---

### Q3: How is JWT Authentication implemented and enforced?
**Answer:**  
1. When a user submits credentials to `POST /auth/login`, Auth Service verifies the username and BCrypt password hash.
2. If valid, Auth Service signs a JSON Web Token using HS256 with a 256-bit secret key, embedding the `sub` (username), `role` (`ROLE_STUDENT` or `ROLE_LIBRARIAN`), issued timestamp, and 24-hour expiration.
3. On every subsequent request, the frontend sends this token in the `Authorization: Bearer <token>` header.
4. Downstream microservices execute a `JwtFilter` extending `OncePerRequestFilter`, validating the cryptographic signature and token expiration, and populating Spring Security's `SecurityContextHolder`.

---

### Q4: How is Role-Based Access Control (RBAC) enforced?
**Answer:**  
RBAC is enforced on two levels:
1. **Frontend Route Guards:** Protected routes (`/admin/*`) inspect the decoded user role stored in React Auth Context. If a student tries to navigate to `/admin/books`, they are redirected to `/catalog`.
2. **Backend Spring Security Method/URL Rules:** In `BookController`, endpoints modifying data (`POST /books`, `PUT /books/{id}`, `DELETE /books/{id}`) require `ROLE_LIBRARIAN`. Any student attempting to issue a `POST` request receives HTTP 403 Forbidden.

---

### Q5: How do microservices communicate with each other?
**Answer:**  
Microservices communicate via synchronous REST APIs using Spring's modern `RestClient`. For example, when a student borrows a book in `LoanService`:
1. `LoanService` validates student quota.
2. It executes an HTTP PUT call to `BookService` (`/books/{id}/borrow`) to decrement available copies.
3. If `BookService` responds with success, `LoanService` records the loan in Supabase and commits the transaction.

---

### Q6: How is database persistence managed with Supabase PostgreSQL?
**Answer:**  
Supabase provides a managed PostgreSQL cluster in the AWS Seoul region (`ap-northeast-2`). Microservices connect using HikariCP over TLS with `sslmode=require`. We use `spring.jpa.hibernate.ddl-auto=update` to automatically synchronize entity schemas while strictly protecting existing table records.

---

### Q7: How does the application handle Render free-tier cold starts?
**Answer:**  
Render free services sleep after 15 minutes of inactivity. When a request wakes a sleeping container, Render temporarily returns an HTTP 502/503 HTML gateway page. We implemented custom Axios response interceptors in `frontend/src/services/api.js` that detect HTML error payloads and convert them into friendly user toasts (*"Backend service is waking up from sleep. Please wait a moment and try again."*) rather than crashing or displaying unstyled HTML.

---

### Q8: What Infrastructure as Code (IaC) is used?
**Answer:**  
We defined Terraform configuration files in `backend/terraform/main.tf` using the official Render Terraform provider. This codifies the provisioning of all 7 web services, environment variables, health check paths, and deployment dependencies.
