terraform {
  required_version = ">= 1.5.0"
  required_providers {
    render = {
      source  = "render-oss/render"
      version = "~> 1.3.0"
    }
  }
}

provider "render" {
  # API key configured via RENDER_API_KEY environment variable
}

variable "owner_id" {
  description = "Render Owner/Team ID"
  type        = string
  default     = "usr-default"
}

variable "region" {
  description = "Deployment region"
  type        = string
  default     = "oregon"
}

variable "repo_url" {
  description = "Git repository URL for backend services"
  type        = string
  default     = "https://github.com/Dhanya-32673/Soa-backend"
}

variable "branch" {
  description = "Deployment branch"
  type        = string
  default     = "main"
}

variable "eureka_url" {
  description = "Central Eureka Service Registry URL"
  type        = string
  default     = "https://eurekaserver-ljtq.onrender.com/eureka/"
}

# -------------------------------------------------------------
# 1. Eureka Server Web Service
# -------------------------------------------------------------
resource "render_web_service" "eureka_server" {
  name           = "eurekaserver-ljtq"
  plan           = "free"
  region         = var.region
  start_command  = "java -jar target/eurekaserver-0.0.1-SNAPSHOT.jar"
  env_vars = {
    SERVER_PORT = {
      value = "8761"
    }
    SPRING_PROFILES_ACTIVE = {
      value = "prod"
    }
  }
  repo_url = var.repo_url
  branch   = var.branch
  root_dir = "eurekaserver"
}

# -------------------------------------------------------------
# 2. API Gateway Web Service
# -------------------------------------------------------------
resource "render_web_service" "api_gateway" {
  name          = "apigateway-2hq4"
  plan          = "free"
  region        = var.region
  start_command = "java -jar target/apigateway-0.0.1-SNAPSHOT.jar"
  env_vars = {
    SERVER_PORT = {
      value = "8080"
    }
    EUREKA_SERVER_URL = {
      value = var.eureka_url
    }
  }
  repo_url = var.repo_url
  branch   = var.branch
  root_dir = "apigateway"
}

# -------------------------------------------------------------
# 3. Book Service Web Service
# -------------------------------------------------------------
resource "render_web_service" "book_service" {
  name          = "bookservice-35ve"
  plan          = "free"
  region        = var.region
  start_command = "java -jar target/bookservice-0.0.1-SNAPSHOT.jar"
  env_vars = {
    SERVER_PORT = {
      value = "8082"
    }
    EUREKA_SERVER_URL = {
      value = var.eureka_url
    }
    SPRING_DATASOURCE_URL = {
      value = "jdbc:postgresql://aws-1-ap-northeast-2.pooler.supabase.com:5432/postgres?sslmode=require"
    }
    SPRING_DATASOURCE_USERNAME = {
      value = "postgres.minfdnvkjxlnrapmgbdd"
    }
  }
  repo_url = var.repo_url
  branch   = var.branch
  root_dir = "bookservice"
}

# -------------------------------------------------------------
# 4. User Service Web Service
# -------------------------------------------------------------
resource "render_web_service" "user_service" {
  name          = "userservice-pmo3"
  plan          = "free"
  region        = var.region
  start_command = "java -jar target/UserService-0.0.1-SNAPSHOT.jar"
  env_vars = {
    SERVER_PORT = {
      value = "8083"
    }
    EUREKA_SERVER_URL = {
      value = var.eureka_url
    }
    SPRING_DATASOURCE_URL = {
      value = "jdbc:postgresql://aws-1-ap-northeast-2.pooler.supabase.com:5432/postgres?sslmode=require"
    }
    SPRING_DATASOURCE_USERNAME = {
      value = "postgres.minfdnvkjxlnrapmgbdd"
    }
  }
  repo_url = var.repo_url
  branch   = var.branch
  root_dir = "UserService"
}

# -------------------------------------------------------------
# 5. Loan Service Web Service
# -------------------------------------------------------------
resource "render_web_service" "loan_service" {
  name          = "loanservice-fo7p"
  plan          = "free"
  region        = var.region
  start_command = "java -jar target/LoanService-0.0.1-SNAPSHOT.jar"
  env_vars = {
    SERVER_PORT = {
      value = "8084"
    }
    EUREKA_SERVER_URL = {
      value = var.eureka_url
    }
    SPRING_DATASOURCE_URL = {
      value = "jdbc:postgresql://aws-1-ap-northeast-2.pooler.supabase.com:5432/postgres?sslmode=require"
    }
    SPRING_DATASOURCE_USERNAME = {
      value = "postgres.minfdnvkjxlnrapmgbdd"
    }
  }
  repo_url = var.repo_url
  branch   = var.branch
  root_dir = "LoanService"
}

# -------------------------------------------------------------
# 6. Auth Service Web Service
# -------------------------------------------------------------
resource "render_web_service" "auth_service" {
  name          = "auth-service-0hai"
  plan          = "free"
  region        = var.region
  start_command = "java -jar target/auth-service-0.0.1-SNAPSHOT.jar"
  env_vars = {
    SERVER_PORT = {
      value = "8081"
    }
    EUREKA_SERVER_URL = {
      value = var.eureka_url
    }
    SPRING_DATASOURCE_URL = {
      value = "jdbc:postgresql://aws-1-ap-northeast-2.pooler.supabase.com:5432/postgres?sslmode=require"
    }
    SPRING_DATASOURCE_USERNAME = {
      value = "postgres.minfdnvkjxlnrapmgbdd"
    }
  }
  repo_url = var.repo_url
  branch   = var.branch
  root_dir = "auth-service"
}

# -------------------------------------------------------------
# 7. Fine Service Web Service
# -------------------------------------------------------------
resource "render_web_service" "fine_service" {
  name          = "fine-service-vt2b"
  plan          = "free"
  region        = var.region
  start_command = "java -jar target/fine-service-0.0.1-SNAPSHOT.jar"
  env_vars = {
    SERVER_PORT = {
      value = "8085"
    }
    EUREKA_SERVER_URL = {
      value = var.eureka_url
    }
    SPRING_DATASOURCE_URL = {
      value = "jdbc:postgresql://aws-1-ap-northeast-2.pooler.supabase.com:5432/postgres?sslmode=require"
    }
    SPRING_DATASOURCE_USERNAME = {
      value = "postgres.minfdnvkjxlnrapmgbdd"
    }
  }
  repo_url = var.repo_url
  branch   = var.branch
  root_dir = "fine-service"
}
