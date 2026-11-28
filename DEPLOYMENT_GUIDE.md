# CLOUD DEPLOYMENT & INFRASTRUCTURE MANUAL

**Platform:** Render Cloud Web Services & Vercel Edge Network  
**Infrastructure as Code (IaC):** Terraform (`backend/terraform/main.tf`) + Render Blueprints (`backend/render.yaml`)  

---

## 1. Live Deployment Blueprint

| Service Name | Render Service Type | Hostname / Live URL | Environment Variables |
|:---|:---|:---|:---|
| **Eureka Server** | Web Service | `https://eurekaserver-ljtq.onrender.com` | `SERVER_PORT=8761`, `SPRING_PROFILES_ACTIVE=prod` |
| **API Gateway** | Web Service | `https://apigateway-2hq4.onrender.com` | `SERVER_PORT=8080`, `EUREKA_SERVER_URL` |
| **Auth Service** | Web Service | `https://auth-service-0hai.onrender.com` | `SERVER_PORT=8081`, `SPRING_DATASOURCE_*`, `EUREKA_SERVER_URL` |
| **Book Service** | Web Service | `https://bookservice-35ve.onrender.com` | `SERVER_PORT=8082`, `SPRING_DATASOURCE_*`, `EUREKA_SERVER_URL` |
| **User Service** | Web Service | `https://userservice-pmo3.onrender.com` | `SERVER_PORT=8083`, `SPRING_DATASOURCE_*`, `EUREKA_SERVER_URL` |
| **Loan Service** | Web Service | `https://loanservice-fo7p.onrender.com` | `SERVER_PORT=8084`, `SPRING_DATASOURCE_*`, `EUREKA_SERVER_URL` |
| **Fine Service** | Web Service | `https://fine-service-vt2b.onrender.com` | `SERVER_PORT=8085`, `SPRING_DATASOURCE_*`, `EUREKA_SERVER_URL` |
| **React Frontend** | Vercel SPA | `https://library-management-one-liard.vercel.app` | `VITE_API_BASE_URL=https://apigateway-2hq4.onrender.com` |

---

## 2. Docker Multi-Stage Build Specification

Each microservice contains a production multi-stage `Dockerfile`:

```dockerfile
# Stage 1: Build JAR using Maven
FROM maven:3.9.6-eclipse-temurin-17 AS builder
WORKDIR /app
COPY pom.xml .
RUN mvn dependency:go-offline -B
COPY src ./src
RUN mvn clean package -DskipTests

# Stage 2: Minimal Distroless / Temurin JRE Runtime
FROM eclipse-temurin:17-jre-jammy
WORKDIR /app
COPY --from=builder /app/target/*.jar app.jar
ENV PORT=8080
EXPOSE ${PORT}
ENTRYPOINT ["sh", "-c", "java -Dserver.port=${PORT} -jar app.jar"]
```

---

## 3. Terraform Infrastructure as Code (IaC) Execution

To provision the infrastructure using Terraform:

```bash
cd backend/terraform
terraform init
terraform plan
terraform apply -auto-approve
```

The configuration defines all 7 Render web services, regions, environment links, and outputs the live endpoints.
