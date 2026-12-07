resource "aws_ecr_repository" "this" {
  name                 = var.name
  image_tag_mutability = "MUTABLE"
  force_delete         = true

  image_scanning_configuration {
    scan_on_push = true
  }
}

data "aws_iam_policy_document" "assume" {
  statement {
    actions = ["sts:AssumeRole"]
    principals {
      type        = "Service"
      identifiers = ["build.apprunner.amazonaws.com"]
    }
  }
}

resource "aws_iam_role" "ecr_access" {
  name               = "${var.name}-apprunner-ecr"
  assume_role_policy = data.aws_iam_policy_document.assume.json
}

resource "aws_iam_role_policy_attachment" "ecr_access" {
  role       = aws_iam_role.ecr_access.name
  policy_arn = "arn:aws:iam::aws:policy/service-role/AWSAppRunnerServicePolicyForECRAccess"
}

# Secrets travel as plain runtime variables to keep the stack simple; they end up
# in the local state file, which is why state must never be committed.
resource "aws_apprunner_service" "this" {
  service_name = var.name

  source_configuration {
    auto_deployments_enabled = false

    authentication_configuration {
      access_role_arn = aws_iam_role.ecr_access.arn
    }

    image_repository {
      image_repository_type = "ECR"
      image_identifier      = "${aws_ecr_repository.this.repository_url}:${var.image_tag}"

      image_configuration {
        port = "8080"
        runtime_environment_variables = merge(
          {
            SERVER_PORT        = "8080"
            MONGODB_URI        = var.mongodb_uri
            ADMIN_AUTH_ENABLED = tostring(var.admin_auth_enabled)
            ADMIN_USERNAME     = var.admin_username
            ADMIN_PASSWORD     = var.admin_password
          },
          var.soft_delete_retention == "" ? {} : { SOFT_DELETE_RETENTION = var.soft_delete_retention }
        )
      }
    }
  }

  instance_configuration {
    cpu    = var.cpu
    memory = var.memory
  }

  health_check_configuration {
    protocol            = "HTTP"
    path                = "/actuator/health"
    interval            = 10
    timeout             = 5
    healthy_threshold   = 1
    unhealthy_threshold = 5
  }

  depends_on = [aws_iam_role_policy_attachment.ecr_access]
}
