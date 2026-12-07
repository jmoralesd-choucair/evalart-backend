variable "atlas_public_key" {
  description = "Atlas API public key. Prefer exporting TF_VAR_atlas_public_key."
  type        = string
  sensitive   = true
}

variable "atlas_private_key" {
  description = "Atlas API private key. Prefer exporting TF_VAR_atlas_private_key."
  type        = string
  sensitive   = true
}

variable "atlas_org_id" {
  description = "Atlas organization ID where the project is created."
  type        = string
}

variable "project_name" {
  description = "Name of the Atlas project."
  type        = string
  default     = "evalart-franchises"
}

variable "cluster_name" {
  description = "Name of the M0 cluster."
  type        = string
  default     = "franchises-m0"
}

variable "region" {
  description = "Atlas region name on AWS available for M0."
  type        = string
  default     = "US_EAST_1"
}

variable "database_name" {
  description = "Database the application uses."
  type        = string
  default     = "franchises"
}

variable "db_username" {
  description = "Application database user."
  type        = string
  default     = "franchises_app"
}

variable "ip_access_list" {
  description = "CIDR blocks allowed to reach the cluster. The default opens it to the world; narrow it for anything beyond a demo."
  type        = list(string)
  default     = ["0.0.0.0/0"]

  validation {
    condition     = length(var.ip_access_list) > 0 && alltrue([for c in var.ip_access_list : can(cidrhost(c, 0))])
    error_message = "ip_access_list must be a non-empty list of valid CIDR blocks."
  }
}
