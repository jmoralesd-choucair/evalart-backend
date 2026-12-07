# Infraestructura con Terraform

Dos stacks independientes (estado local):

| Stack | Qué crea |
|---|---|
| `atlas/` | Proyecto Atlas, clúster **M0** (gratis) en AWS, usuario `readWrite` sobre la base `franchises`, lista de acceso IP |
| `aws-app-runner/` | Repositorio ECR, rol IAM de acceso a ECR, servicio **AWS App Runner** (puerto 8080, health `/actuator/health`) |

> El estado es local (`terraform.tfstate`, ignorado por git). El estado de `aws-app-runner` contiene `MONGODB_URI` y `ADMIN_PASSWORD` en claro: no se debe compartir ni subir al repositorio. El backend remoto queda fuera de alcance.

## Costos

- Atlas M0: gratuito (un clúster M0 por proyecto, límite de uno por organización/proyecto según cuenta).
- App Runner: **de pago** (instancia aprovisionada de memoria + CPU activa). Con 0,5 vCPU / 1 GB son unos pocos dólares al mes; ECR cobra almacenamiento mínimo. Conviene ejecutar `terraform destroy` al terminar.

## Prerrequisitos

- Terraform >= 1.6, Docker, AWS CLI v2.
- Atlas: una organización y una API key (Organization Access Manager > API Keys) con rol `Organization Project Creator`.
- AWS: credenciales configuradas (`aws configure` o variables `AWS_*`) con permisos sobre ECR, IAM y App Runner.

```bash
export TF_VAR_atlas_public_key="..."
export TF_VAR_atlas_private_key="..."
```

## 1. Atlas

```bash
cd infra/terraform/atlas
cp terraform.tfvars.example terraform.tfvars   # se completa atlas_org_id
terraform init
terraform plan
terraform apply
```

`ip_access_list` abre por defecto `0.0.0.0/0` (App Runner no tiene IP de salida fija). Es aceptable para una demo; para producción se debe restringir el acceso o usar PrivateLink/VPC peering (requiere clúster de pago).

La cadena de conexión queda en la salida sensible `mongodb_uri` (incluye la base `franchises`):

```bash
terraform output -raw mongodb_uri
```

## 2. Repositorio ECR

```bash
cd ../aws-app-runner
cp terraform.tfvars.example terraform.tfvars
export TF_VAR_mongodb_uri="$(terraform -chdir=../atlas output -raw mongodb_uri)"
export TF_VAR_admin_password="una-clave-de-12+-caracteres"
terraform init
terraform apply -target=aws_ecr_repository.this
```

> **Panel de admin**: la aplicación arranca con el panel abierto (sin login), pero este despliegue es público en internet, así que la variable `admin_auth_enabled` vale `true` por defecto y pasa `ADMIN_AUTH_ENABLED=true` a App Runner: el panel exige `admin_username` / `admin_password`. Solo debe ponerse en `false` si se acepta que cualquiera pueda modificar datos desde `/admin`.

## 3. Construir y subir la imagen

Desde la raíz del repo (requiere el `Dockerfile`):

```bash
ECR_URL="$(terraform -chdir=infra/terraform/aws-app-runner output -raw ecr_repository_url)"
REGION=us-east-1

aws ecr get-login-password --region "$REGION" \
  | docker login --username AWS --password-stdin "${ECR_URL%%/*}"
docker build --platform linux/amd64 -t "$ECR_URL:latest" .
docker push "$ECR_URL:latest"
```

App Runner solo ejecuta imágenes `linux/amd64`; `--platform` es necesario al construir desde Apple Silicon (arm64).

## 4. Desplegar App Runner

```bash
cd infra/terraform/aws-app-runner
terraform apply
terraform output service_url
```

Los despliegues automáticos están desactivados: tras subir una imagen nueva se ejecuta `aws apprunner start-deployment --service-arn <arn>` o `terraform apply` con otro `image_tag`.

## 5. Verificar

```bash
URL="$(terraform output -raw service_url)"
curl "$URL/actuator/health"    # {"status":"UP"}
```

## Atajo

`infra/deploy-aws.sh` encadena los pasos anteriores (Atlas, ECR, imagen, App Runner). Requiere exportar `TF_VAR_atlas_public_key`, `TF_VAR_atlas_private_key` y `TF_VAR_admin_password`, y haber copiado `terraform.tfvars` de `atlas/` (con `atlas_org_id`).

```bash
./infra/deploy-aws.sh
```

## Destruir

```bash
cd infra/terraform/aws-app-runner && terraform destroy
cd ../atlas && terraform destroy
```

El repositorio ECR se elimina aunque contenga imágenes (`force_delete = true`).
