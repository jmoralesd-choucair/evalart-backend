variable "aws_region" {
  description = "AWS region (must support App Runner)."
  type        = string
  default     = "us-east-1"
}

variable "name" {
  description = "Base name for the ECR repository, IAM role and App Runner service."
  type        = string
  default     = "franchises-api"
}

variable "image_tag" {
  description = "Tag of the image in ECR that App Runner deploys."
  type        = string
  default     = "latest"
}

variable "mongodb_uri" {
  description = "MongoDB connection string (output mongodb_uri of the atlas stack)."
  type        = string
  sensitive   = true
}

variable "admin_auth_enabled" {
  description = "Value for ADMIN_AUTH_ENABLED. The application defaults to an open panel, but this deployment is reachable from the internet, so the login stays on unless you explicitly turn it off."
  type        = bool
  default     = true
}

variable "admin_username" {
  description = "Admin panel username."
  type        = string
  default     = "admin"
}

variable "admin_password" {
  description = "Admin panel password."
  type        = string
  sensitive   = true

  validation {
    condition     = length(var.admin_password) >= 12
    error_message = "admin_password must be at least 12 characters."
  }
}

variable "soft_delete_retention" {
  description = "Value for SOFT_DELETE_RETENTION; empty keeps the application default."
  type        = string
  default     = ""
}

variable "cpu" {
  description = "App Runner vCPU units (256, 512, 1024, 2048, 4096)."
  type        = string
  default     = "512"
}

variable "memory" {
  description = "App Runner memory in MB (512, 1024, 2048, ...)."
  type        = string
  default     = "1024"
}
