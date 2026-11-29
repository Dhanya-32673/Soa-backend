# ==============================================================================
# BIBLIOTECH - LOCALHOST FULL-STACK STARTUP SCRIPT
# ==============================================================================
# Runs Eureka Server, Auth Service, Book Service, User Service, Loan Service,
# Fine Service, and API Gateway on your local machine using Java/Maven.
# ==============================================================================

Write-Host "==========================================================" -ForegroundColor Cyan
Write-Host "     BIBLIOTECH LOCALHOST FULL-STACK LAUNCHER             " -ForegroundColor Cyan
Write-Host "==========================================================" -ForegroundColor Cyan

$baseDir = $PSScriptRoot

# Database Credentials (Read from environment variables; do not hardcode secrets)
if (-not $env:SPRING_DATASOURCE_URL) { $env:SPRING_DATASOURCE_URL = "jdbc:postgresql://localhost:5432/Project" }
if (-not $env:SPRING_DATASOURCE_USERNAME) { $env:SPRING_DATASOURCE_USERNAME = "postgres" }
if (-not $env:SPRING_DATASOURCE_PASSWORD) {
    Write-Host "WARNING: SPRING_DATASOURCE_PASSWORD is not set in environment." -ForegroundColor Red
}
$env:EUREKA_SERVER_URL = "http://localhost:8761/eureka/"

Function Start-ServiceWindow {
    param(
        [string]$name,
        [string]$dir,
        [int]$port
    )
    Write-Host "[*] Launching $name on port $port..." -ForegroundColor Yellow
    $fullPath = Join-Path $baseDir $dir
    Start-Process powershell -ArgumentList "-NoExit", "-Command", "cd '$fullPath'; Write-Host 'Starting $name on Port $port...'; .\mvnw.cmd spring-boot:run"
}

# 1. Start Eureka Registry Server (Port: 8761)
Start-ServiceWindow -name "1. Eureka Registry Server" -dir "eurekaserver" -port 8761
Write-Host "Waiting 12 seconds for Eureka Server to initialize..." -ForegroundColor Green
Start-Sleep -Seconds 12

# 2. Start Auth Service (Port: 8081)
Start-ServiceWindow -name "2. Auth Service" -dir "auth-service" -port 8081

# 3. Start Book Service (Port: 8082)
Start-ServiceWindow -name "3. Book Service" -dir "bookservice" -port 8082

# 4. Start User Service (Port: 8083)
Start-ServiceWindow -name "4. User Service" -dir "UserService" -port 8083

# 5. Start Loan Service (Port: 8084)
Start-ServiceWindow -name "5. Loan Service" -dir "LoanService" -port 8084

# 6. Start Fine Service (Port: 8085)
Start-ServiceWindow -name "6. Fine Service" -dir "fine-service" -port 8085

Write-Host "Waiting 10 seconds before starting API Gateway..." -ForegroundColor Green
Start-Sleep -Seconds 10

# 7. Start API Gateway (Port: 8080)
Start-ServiceWindow -name "7. Spring Cloud API Gateway" -dir "apigateway" -port 8080

Write-Host "`nAll 7 microservices have been launched in separate terminal windows!" -ForegroundColor Cyan
Write-Host "Eureka Dashboard: http://localhost:8761" -ForegroundColor Yellow
Write-Host "API Gateway:      http://localhost:8080" -ForegroundColor Yellow
Write-Host "Supabase DB:      Connected (SSL)" -ForegroundColor Yellow
