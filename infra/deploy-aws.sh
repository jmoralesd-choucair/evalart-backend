#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ATLAS="$ROOT/infra/terraform/atlas"
APPRUNNER="$ROOT/infra/terraform/aws-app-runner"

: "${TF_VAR_atlas_public_key:?Exporta TF_VAR_atlas_public_key}"
: "${TF_VAR_atlas_private_key:?Exporta TF_VAR_atlas_private_key}"
: "${TF_VAR_admin_password:?Exporta TF_VAR_admin_password (min. 12 caracteres)}"

IMAGE_TAG="${IMAGE_TAG:-latest}"
REGION="${AWS_REGION:-us-east-1}"
export TF_VAR_image_tag="$IMAGE_TAG" TF_VAR_aws_region="$REGION"

echo "==> 1/4 Atlas: clúster M0, usuario y acceso de red"
terraform -chdir="$ATLAS" init -input=false
terraform -chdir="$ATLAS" apply -input=false -auto-approve
TF_VAR_mongodb_uri="$(terraform -chdir="$ATLAS" output -raw mongodb_uri)"
export TF_VAR_mongodb_uri

echo "==> 2/4 ECR: creando repositorio"
terraform -chdir="$APPRUNNER" init -input=false
terraform -chdir="$APPRUNNER" apply -input=false -auto-approve -target=aws_ecr_repository.this
ECR_URL="$(terraform -chdir="$APPRUNNER" output -raw ecr_repository_url)"

echo "==> 3/4 Imagen: build y push a $ECR_URL:$IMAGE_TAG"
aws ecr get-login-password --region "$REGION" | docker login --username AWS --password-stdin "${ECR_URL%%/*}"
docker build --platform linux/amd64 -t "$ECR_URL:$IMAGE_TAG" "$ROOT"
docker push "$ECR_URL:$IMAGE_TAG"

echo "==> 4/4 App Runner: desplegando servicio"
terraform -chdir="$APPRUNNER" apply -input=false -auto-approve

echo
echo "Listo. URL: $(terraform -chdir="$APPRUNNER" output -raw service_url)"
echo "Health:    $(terraform -chdir="$APPRUNNER" output -raw service_url)/actuator/health"
