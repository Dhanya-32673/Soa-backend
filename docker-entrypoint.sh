#!/bin/sh
set -e

SERVICE_INPUT="${SERVICE_NAME:-all}"
SERVICE=$(echo "$SERVICE_INPUT" | tr '[:upper:]' '[:lower:]')

if [ "$SERVICE" = "all" ]; then
  JVM_OPTS="${JAVA_OPTS:--Xms24m -Xmx64m -XX:+UseSerialGC -XX:TieredStopAtLevel=1}"

  echo "Starting Eureka Server on internal port 8761..."
  java $JVM_OPTS -jar /app/jars/eurekaserver.jar --server.port=8761 &
  EUREKA_PID=$!

  echo "Waiting for Eureka Server (127.0.0.1:8761)..."
  i=0
  while [ $i -lt 45 ]; do
    if nc -z 127.0.0.1 8761 >/dev/null 2>&1; then
      echo "Eureka Server is ready."
      break
    fi
    i=$((i + 1))
    sleep 1
  done

  echo "Starting downstream microservices..."
  java $JVM_OPTS -jar /app/jars/auth-service.jar --server.port=8081 &
  java $JVM_OPTS -jar /app/jars/userservice.jar --server.port=8082 &
  java $JVM_OPTS -jar /app/jars/bookservice.jar --server.port=8083 &
  java $JVM_OPTS -jar /app/jars/loanservice.jar --server.port=8084 &
  java $JVM_OPTS -jar /app/jars/fine-service.jar --server.port=8085 &

  sleep 5
  echo "Starting API Gateway on port ${PORT:-8080}..."
  exec java $JVM_OPTS -jar /app/jars/apigateway.jar --server.port="${PORT:-8080}"
else
  # Individual microservice mode (Render Web Service)
  case "$SERVICE" in
    "auth"|"auth-service"|"authservice")
      JAR_NAME="auth-service.jar"
      ;;
    "user"|"userservice"|"user-service")
      JAR_NAME="userservice.jar"
      ;;
    "book"|"bookservice"|"book-service")
      JAR_NAME="bookservice.jar"
      ;;
    "loan"|"loanservice"|"loan-service")
      JAR_NAME="loanservice.jar"
      ;;
    "fine"|"fine-service"|"fineservice")
      JAR_NAME="fine-service.jar"
      ;;
    "gateway"|"apigateway"|"api-gateway")
      JAR_NAME="apigateway.jar"
      ;;
    "eureka"|"eurekaserver"|"eureka-server")
      JAR_NAME="eurekaserver.jar"
      ;;
    *)
      JAR_NAME="${SERVICE}.jar"
      ;;
  esac

  JVM_OPTS="${JAVA_OPTS:--XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0}"
  JAR_PATH="/app/jars/${JAR_NAME}"

  if [ ! -f "$JAR_PATH" ]; then
    echo "Unknown or missing SERVICE_NAME: $SERVICE_INPUT (looked for $JAR_PATH)" >&2
    echo "Available JARs in /app/jars:" >&2
    ls -la /app/jars >&2
    exit 1
  fi

  echo "Starting microservice '${SERVICE_INPUT}' using ${JAR_NAME} on port ${PORT:-8080}..."
  exec java $JVM_OPTS -jar "$JAR_PATH" --server.port="${PORT:-8080}"
fi
