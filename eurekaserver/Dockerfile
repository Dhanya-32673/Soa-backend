# ==============================================================================
# Stage 1: Build Spring Boot Application (Eureka Server)
# ==============================================================================
FROM maven:3.9.9-eclipse-temurin-17-alpine AS build

WORKDIR /app

# Cache Maven dependencies
COPY pom.xml .
RUN mvn dependency:go-offline -B

# Copy source and build executable JAR
COPY src ./src
RUN mvn clean package -DskipTests -B

# ==============================================================================
# Stage 2: Minimal Non-Root JRE Runtime
# ==============================================================================
FROM eclipse-temurin:17-jre-alpine

WORKDIR /app
RUN apk add --no-cache curl && \
    addgroup -S appgroup && adduser -S appuser -G appgroup

COPY --from=build /app/target/*.jar app.jar
RUN chown appuser:appgroup /app/app.jar

USER appuser
EXPOSE 8761

ENTRYPOINT ["sh", "-c", "exec java -XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0 ${JAVA_OPTS:-} -jar /app/app.jar"]
