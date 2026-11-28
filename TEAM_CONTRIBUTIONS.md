# TEAM RESPONSIBILITIES & CONTRIBUTION LOG

**Project:** Bibliotech – Academic Resource & Circulation Management Platform  
**Course / Evaluation:** SOA & Cloud Microservices Project (Reviews 1, 2, and Final Review)  

---

## 1. Member Contribution Matrix

| Team Member | Primary Roles & Modules | Key Implementations & Deliverables |
|:---|:---|:---|
| **Member 1 (Lead Architect & Backend)** | Microservices Architecture, API Gateway, Eureka Registry | - Implemented Spring Cloud Netflix Eureka Server & client registration.<br>- Configured Spring Cloud API Gateway with dynamic routing and CORS.<br>- Dockerized backend services and authored Terraform IaC configurations. |
| **Member 2 (Security & Service Engineer)** | Auth Service, User Service, Spring Security & JWT | - Built Auth Service with JJWT signing, validation, and token expiration.<br>- Configured Spring Security 6 filter chains with BCrypt password hashing.<br>- Built User Service with student ID mappings and token loan quota management. |
| **Member 3 (Domain Logic & Persistence)** | Book Service, Loan Service, Fine Service & Supabase | - Implemented Book Service catalog with full CRUD, inventory locks, and validation.<br>- Developed Loan Service circulation workflows and inter-service RestClient calls.<br>- Engineered Fine Service overdue penalty calculation and Supabase PostgreSQL schema. |
| **Member 4 (Frontend Lead & QA)** | React SPA Client, UI/UX, Testing & Integration | - Built React 18 + Vite frontend SPA with Tailwind CSS and responsive layouts.<br>- Implemented Admin Book Management page (Search, Filter, Modal CRUD, Delete safety).<br>- Executed JUnit 5 integration test suites, MockMvc tests, and end-to-end API validations. |

---

## 2. Commit Strategy & Code Governance

- **Branching Model:** Trunk-based development with feature branches merged into `main`.
- **Commit Convention:** Standardized Conventional Commits (`feat:`, `fix:`, `docs:`, `test:`, `refactor:`).
- **Zero Credentials Policy:** No sensitive secrets, database passwords, or JWT keys committed to source control; all supplied via environment variables.
