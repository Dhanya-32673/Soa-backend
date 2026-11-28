#!/bin/sh
set -e

SERVICE="${SERVICE_NAME:-all}"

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
  JVM_OPTS="${JAVA_OPTS:--XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0}"
  JAR_PATH="/app/jars/${SERVICE}.jar"
  if [ ! -f "$JAR_PATH" ]; then
    echo "Unknown SERVICE_NAME: $SERVICE" >&2
    exit 1
  fi
  echo "Starting ${SERVICE} on port ${PORT:-8080}..."
  exec java $JVM_OPTS -jar "$JAR_PATH" --server.port="${PORT:-8080}"
fi
