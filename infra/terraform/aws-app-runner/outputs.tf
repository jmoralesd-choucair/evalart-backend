output "service_url" {
  description = "Public URL of the App Runner service."
  value       = "https://${aws_apprunner_service.this.service_url}"
}

output "ecr_repository_url" {
  description = "ECR repository URL to push the image to."
  value       = aws_ecr_repository.this.repository_url
}
