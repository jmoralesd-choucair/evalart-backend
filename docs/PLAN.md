# Planeación técnica — API de Franquicias

## 1. Alcance

### 1.1 Explícito en el requerimiento

| # | Criterio | Cómo se cumple |
|---|----------|----------------|
| AC1 | Spring Boot | Spring Boot 4.1.x, Java 21, Maven |
| AC2 | Agregar franquicia | `POST /api/v1/franchises` |
| AC3 | Agregar sucursal a franquicia | `POST /api/v1/franchises/{franchiseId}/branches` |
| AC4 | Agregar producto a sucursal | `POST /api/v1/franchises/{franchiseId}/branches/{branchId}/products` |
| AC5 | Eliminar producto de sucursal | `DELETE /api/v1/franchises/{franchiseId}/branches/{branchId}/products/{productId}` |
| AC6 | Modificar stock | `PATCH /api/v1/franchises/{franchiseId}/branches/{branchId}/products/{productId}/stock` |
| AC7 | Producto con más stock por sucursal | `GET /api/v1/franchises/{franchiseId}/top-stock-products` → lista `{branchId, branchName, productId, productName, stock}` |
| AC8 | Persistencia en la nube | MongoDB (local en Docker, MongoDB Atlas en nube) |
| +1 | Docker | `Dockerfile` multi-stage + `docker-compose.yml` |
| +2 | Programación reactiva/funcional | Spring WebFlux + Spring Data MongoDB Reactive (Reactor) |
| +3 | Actualizar nombre de franquicia | `PATCH /api/v1/franchises/{franchiseId}` |
| +4 | Actualizar nombre de sucursal | `PATCH /api/v1/franchises/{franchiseId}/branches/{branchId}` |
| +5 | Actualizar nombre de producto | `PATCH /api/v1/franchises/{franchiseId}/branches/{branchId}/products/{productId}` |
| +6 | IaC | Terraform: clúster MongoDB Atlas (M0) + usuario + acceso de red |
| +7 | Despliegue en nube | Terraform + guía para AWS App Runner (imagen en ECR) contra Atlas. Preparado, requiere credenciales del evaluador |
| Nota | Flujo git | Ramas `feat/*`, `fix/*`, `doc/*` → `develop` → `master`, tags SemVer |
| Nota | Documentación local | `README.md` + `GETTINGSTARTED.md` |

### 1.2 Solicitado adicionalmente por el cliente (fuera del enunciado original)

- Arranque *plug and play*: un único comando (`./start.sh` / `start.ps1`) que valida Docker, verifica puertos libres, construye, levanta, espera el healthcheck y abre/muestra la app.
- Swagger/OpenAPI con ejemplos y valores por defecto en cada campo.
- POO + SOLID + KISS + YAGNI.
- Pruebas automatizadas.
- CRUD completo (listar, consultar, crear, actualizar, eliminar, restaurar) para franquicias, sucursales y productos.
- Soft delete con retención de 30 días y purga automática.
- Panel de administración web con bitácora de cambios (estilo Django admin).
- Versionamiento `MAYOR.MINOR.FIX`.
- Convenciones de ramas `feat/`, `fix/`, `doc/`.
- Código autodocumentado; comentarios solo para el "por qué".

### 1.3 Valor agregado propuesto (no detallado en ningún lado)

- Errores en formato RFC 9457 (`ProblemDetail`) con códigos coherentes: 400 validación, 404 no existe, 409 nombre duplicado.
- Unicidad de nombres (sin distinguir mayúsculas) entre registros activos: franquicia global, sucursal dentro de su franquicia, producto dentro de su sucursal.
- Borrado en cascada lógico: eliminar una franquicia elimina lógicamente sus sucursales y productos con la misma marca de tiempo; restaurar revierte la cascada.
- Purga física por índice TTL de MongoDB (`expireAfterSeconds = 30 días` sobre `deletedAt`), sin cron propio.
- Desempate determinista en AC7: mayor stock y, ante empate, nombre ascendente. Sucursales sin productos no aparecen.
- Panel protegido con Spring Security (usuario/clave por variables de entorno); la API pública queda abierta como pide el enunciado.
- Actuator `health`/`info` para healthcheck de Docker y versión expuesta.
- CI en GitHub Actions (build + tests).
- `CHANGELOG.md` (Keep a Changelog).

## 2. Decisiones de arquitectura

| Decisión | Elección | Motivo |
|----------|----------|--------|
| Stack | WebFlux + Reactive Mongo | Cumple el plus reactivo de extremo a extremo, sin bloqueos |
| Modelo | 3 colecciones (`franchises`, `branches`, `products`) con referencias | KISS: TTL por documento, consultas e índices simples; un documento embebido haría difícil el soft delete y la purga por nivel |
| Capas | `api` → `service` → `domain` (+ `admin`, `audit`, `config`) | Capas claras sin la ceremonia de hexagonal completa (YAGNI) |
| SOLID | Controladores delgados, un servicio por agregado, dependencias por interfaz (repositorios Spring Data), DTOs inmutables (`record`), mapeo aislado | SRP / DIP / ISP |
| Auditoría | `AuditLogService` invocado desde los servicios en cada mutación (CREATE, UPDATE, DELETE, RESTORE) con cambios antes/después | Una sola fuente para API y panel |
| Panel | Thymeleaf reactivo en `/admin` | Sin frontend aparte (KISS) |
| Pruebas | Unitarias (Mockito + StepVerifier), slice `@WebFluxTest`, integración con Testcontainers (se omiten si no hay Docker) | Pirámide de pruebas |

## 3. Modelo de datos

```
Franchise { id, name, createdAt, updatedAt, deletedAt? }
Branch    { id, franchiseId, name, createdAt, updatedAt, deletedAt? }
Product   { id, franchiseId, branchId, name, stock>=0, createdAt, updatedAt, deletedAt? }
AuditLog  { id, timestamp, actor, action, entityType, entityId, entityName, changes }
```

## 4. Flujo de trabajo y versiones

| Rama | Contenido | Versión al integrar |
|------|-----------|---------------------|
| `doc/technical-plan` | Este plan | — |
| `feat/project-bootstrap` | pom, app base, dominio, persistencia, soft delete, TTL | — |
| `feat/franchise-crud-api` | Servicios, auditoría, REST, Swagger, errores, pruebas | `v0.1.0` |
| `feat/admin-panel` | Panel, papelera, bitácora, seguridad | `v0.2.0` |
| `feat/docker-plug-and-play` | Dockerfile, compose, `start.sh`/`start.ps1` | `v0.3.0` |
| `feat/terraform-atlas` | IaC MongoDB Atlas + despliegue | `v0.4.0` |
| `doc/readme-gettingstarted` | README, GETTINGSTARTED, CHANGELOG | `v1.0.0` |

Integración: `feat/*` → `develop` (merge `--no-ff`), release `develop` → `master` con tag.

## 5. Ejecución multiagente

| Rol | Modelo | Tareas |
|-----|--------|--------|
| Arquitecto | Opus | Plan, contratos, revisión de código, merges, versiones |
| Desarrollo | Sonnet | Implementación de cada rama `feat/*` y documentación |
| Operación | Haiku | Ejecutar builds, pruebas, scripts y reportar la salida de consola |
