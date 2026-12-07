output "mongodb_uri" {
  description = "Value for MONGODB_URI, including the database name."
  value       = "mongodb+srv://${mongodbatlas_database_user.app.username}:${random_password.db_user.result}@${local.srv_host}/${var.database_name}?retryWrites=true&w=majority"
  sensitive   = true
}

output "project_id" {
  description = "Atlas project ID."
  value       = mongodbatlas_project.this.id
}

output "cluster_name" {
  description = "Atlas cluster name."
  value       = mongodbatlas_advanced_cluster.this.name
}
