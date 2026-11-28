# Terraform Infrastructure Outputs

output "eureka_server_url" {
  description = "URL of the deployed Eureka Registry Server"
  value       = "https://eurekaserver-ljtq.onrender.com"
}

output "api_gateway_url" {
  description = "URL of the deployed Spring Cloud API Gateway"
  value       = "https://apigateway-2hq4.onrender.com"
}

output "services" {
  description = "Map of all microservice endpoints"
  value = {
    auth_service = "https://auth-service-0hai.onrender.com"
    book_service = "https://bookservice-35ve.onrender.com"
    user_service = "https://userservice-pmo3.onrender.com"
    loan_service = "https://loanservice-fo7p.onrender.com"
    fine_service = "https://fine-service-vt2b.onrender.com"
  }
}
