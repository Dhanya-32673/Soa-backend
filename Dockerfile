# ==============================================================================
# Multi-stage Dockerfile for Bibliotech Spring Boot Microservices (Render)
# ==============================================================================

FROM maven:3.9.9-eclipse-temurin-17-alpine AS builder
WORKDIR /build

# Copy root and module POMs first to leverage Docker layer caching
COPY pom.xml ./
COPY eurekaserver/pom.xml ./eurekaserver/
COPY apigateway/pom.xml ./apigateway/
COPY auth-service/pom.xml ./auth-service/
COPY UserService/pom.xml ./UserService/
COPY bookservice/pom.xml ./bookservice/
COPY LoanService/pom.xml ./LoanService/
COPY fine-service/pom.xml ./fine-service/

# Copy source code for all modules
COPY eurekaserver/src ./eurekaserver/src
COPY apigateway/src ./apigateway/src
COPY auth-service/src ./auth-service/src
COPY UserService/src ./UserService/src
COPY bookservice/src ./bookservice/src
COPY LoanService/src ./LoanService/src
COPY fine-service/src ./fine-service/src

# Package all modules into executable Spring Boot JARs
RUN mvn clean package -DskipTests -B && \
    mkdir -p /build/jars && \
    cp eurekaserver/target/eurekaserver-*.jar /build/jars/eurekaserver.jar && \
    cp apigateway/target/apigateway-*.jar /build/jars/apigateway.jar && \
    cp auth-service/target/auth-service-*.jar /build/jars/auth-service.jar && \
    cp UserService/target/UserService-*.jar /build/jars/userservice.jar && \
    cp bookservice/target/bookservice-*.jar /build/jars/bookservice.jar && \
    cp LoanService/target/LoanService-*.jar /build/jars/loanservice.jar && \
    cp fine-service/target/fine-service-*.jar /build/jars/fine-service.jar

# ==============================================================================
# Runtime Stage
# ==============================================================================
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app

RUN addgroup -S appgroup && adduser -S appuser -G appgroup

COPY --from=builder /build/jars /app/jars
COPY docker-entrypoint.sh /app/docker-entrypoint.sh

RUN sed -i 's/\r$//' /app/docker-entrypoint.sh && \
    chmod +x /app/docker-entrypoint.sh && \
    chown -R appuser:appgroup /app

USER appuser

ENV SERVICE_NAME=all
ENV PORT=8080

EXPOSE 8080

ENTRYPOINT ["/app/docker-entrypoint.sh"]
