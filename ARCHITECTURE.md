# SYSTEM ARCHITECTURE & TOPOLOGY SPECIFICATION

**Platform:** Bibliotech Academic Resource & Circulation Management System  
**Pattern:** Distributed Microservices Architecture with Reactive API Gateway & Dynamic Registry  

---

## 1. High-Level Architecture Diagram

```
                                  +---------------------------------------+
                                  |         Vercel React 18 SPA           |
                                  | (library-management-one-liard.vercel) |
                                  +---------------------------------------+
                                                      |
                                                      | HTTPS / REST (JWT)
                                                      v
                                  +---------------------------------------+
                                  |       Spring Cloud API Gateway        |
                                  |       (apigateway-2hq4.onrender.com)  |
                                  +---------------------------------------+
                                         |         |         |         |
         +-------------------------------+         |         |         +-------------------------------+
         |                                         |         |                                         |
         v                                         v         v                                         v
+------------------+                      +------------------+                      +------------------+
|   Auth Service   |                      |   Book Service   |                      |   User Service   |
| (Port 8081/443)  |                      | (Port 8082/443)  |                      | (Port 8083/443)  |
+------------------+                      +------------------+                      +------------------+
         |                                         |                                         |
         |                                         |                                         |
         +-----------------------------------------+-----------------------------------------+
                                                   |
                        +--------------------------+--------------------------+
                        |                                                     |
                        v                                                     v
             +--------------------+                                +--------------------+
             |    Loan Service    |                                |    Fine Service    |
             |  (Port 8084/443)   |                                |  (Port 8085/443)   |
             +--------------------+                                +--------------------+
                        |                                                     |
                        +--------------------------+--------------------------+
                                                   |
                                                   v
                               +---------------------------------------+
                               |     Eureka Discovery Registry         |
                               |    (eurekaserver-ljtq.onrender.com)   |
                               +---------------------------------------+
                                                   |
                                                   v
                               +---------------------------------------+
                               |      Supabase PostgreSQL Cluster      |
                               | (aws-1-ap-northeast-2.pooler:5432)    |
                               +---------------------------------------+
```

---

## 2. Component Directory & Responsibilities

### 1. Eureka Server (`eurekaserver`)
- **Port:** 8761 (internal), 443 (Render HTTPS)
- **Technology:** Spring Cloud Netflix Eureka Server
- **Role:** Centralized service registry. Microservices periodically send heartbeats (every 30s) and register their public/internal hostnames for dynamic discovery.

### 2. API Gateway (`apigateway`)
- **Port:** 8080 (internal), 443 (Render HTTPS)
- **Technology:** Spring Cloud Gateway (Project Reactor Netty)
- **Role:** Single point of entry. Enforces global CORS policies, intercepts requests, handles route rewrites, and balances load across downstream service instances.

### 3. Auth Service (`auth-service`)
- **Port:** 8081 (internal), 443 (Render HTTPS)
- **Technology:** Spring Boot 3, Spring Security 6, JJWT
- **Role:** Authenticates credentials, signs JWT bearer tokens (HS256) with role claims (`ROLE_STUDENT`, `ROLE_LIBRARIAN`), and registers new academic members.

### 4. Book Service (`bookservice`)
- **Port:** 8082 (internal), 443 (Render HTTPS)
- **Technology:** Spring Boot 3, Spring Data JPA
- **Role:** Manages the academic catalog. Implements complete CRUD operations, availability tracking, and atomic inventory increment/decrement routines during borrowing and returns.

### 5. User Service (`UserService`)
- **Port:** 8083 (internal), 443 (Render HTTPS)
- **Technology:** Spring Boot 3, Spring Data JPA
- **Role:** Manages user profiles, department mappings, membership statuses, and student ID lookups.

### 6. Loan Service (`LoanService`)
- **Port:** 8084 (internal), 443 (Render HTTPS)
- **Technology:** Spring Boot 3, Spring Data JPA, RestClient
- **Role:** Orchestrates circulation workflows. Verifies student token borrowing quotas, checks out books via inter-service calls to Book Service, tracks due dates, and records returns.

### 7. Fine Service (`fine-service`)
- **Port:** 8085 (internal), 443 (Render HTTPS)
- **Technology:** Spring Boot 3, Spring Data JPA
- **Role:** Calculates daily overdue penalties, generates fine statements, and handles librarian payment settlement clearances.

---

## 3. Communication Patterns

1. **Client-to-Backend:** Asynchronous HTTPS REST calls from React SPA to API Gateway using JWT Bearer authentication headers.
2. **Service Discovery:** Microservices self-register with Eureka on startup and discover peer instances using service virtual names.
3. **Synchronous Inter-Service Calls:** Microservices communicate using Spring `RestClient` or `RestTemplate` configured with load-balanced service identifiers.
4. **Data Persistence:** Spring Data JPA over connection-pooled TLS JDBC to Supabase PostgreSQL.
