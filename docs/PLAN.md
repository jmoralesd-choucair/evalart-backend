# Planeación técnica — API de Franquicias

Este documento recoge la planeación original y su evolución. La documentación vigente de uso está en [README.md](../README.md) y [GETTINGSTARTED.md](../GETTINGSTARTED.md); el historial de cambios, en [CHANGELOG.md](../CHANGELOG.md).

## 1. Alcance

### 1.1 Explícito en el requerimiento

Todas las rutas existen en español (`/api/v1/es/...`) y en inglés (`/api/v1/en/...`); se muestra la ruta en inglés y su equivalente en español.

| # | Criterio | Cómo se cumple |
|---|----------|----------------|
| AC1 | Spring Boot | Spring Boot 4.1.3, Java 21, Gradle (wrapper `./gradlew`) |
| AC2 | Agregar franquicia | `POST /api/v1/en/franchises` · `POST /api/v1/es/franquicias` |
| AC3 | Agregar sucursal a franquicia | `POST /api/v1/en/franchises/{franchiseId}/branches` · `.../franquicias/{franchiseId}/sucursales` |
| AC4 | Agregar producto a sucursal | `POST /api/v1/en/franchises/{franchiseId}/branches/{branchId}/products` · `.../sucursales/{branchId}/productos` |
| AC5 | Eliminar producto de sucursal | `DELETE .../branches/{branchId}/products/{productId}` · `DELETE .../sucursales/{branchId}/productos/{productId}` |
| AC6 | Modificar stock | `PATCH .../products/{productId}/stock` (absoluto) y `POST .../products/{productId}/stock/movements` (relativo, atómico) |
| AC7 | Producto con más stock por sucursal | `GET /api/v1/en/franchises/{franchiseId}/top-stock-products` · `GET /api/v1/es/franquicias/{franchiseId}/productos-mayor-stock` → lista `{branchId, branchName, productId, productName, stock}` |
| AC8 | Persistencia en la nube | MongoDB (local en Docker, MongoDB Atlas en la nube) |
| +1 | Docker | `Dockerfile` multi-stage + `docker-compose.yml` |
| +2 | Programación reactiva/funcional | Spring WebFlux + Spring Data MongoDB Reactive (Reactor) |
| +3 | Actualizar nombre de franquicia | `PATCH /api/v1/en/franchises/{franchiseId}` |
| +4 | Actualizar nombre de sucursal | `PATCH .../franchises/{franchiseId}/branches/{branchId}` |
| +5 | Actualizar nombre de producto | `PATCH .../branches/{branchId}/products/{productId}` |
| +6 | IaC | Terraform: clúster MongoDB Atlas (M0) + usuario + acceso de red |
| +7 | Despliegue en nube | Terraform + guía para AWS App Runner (imagen en ECR) contra Atlas. Preparado; requiere credenciales del evaluador |
| Nota | Flujo git | Ramas `feat/`, `fix/`, `doc/` con versión → `develop` → `master` |
| Nota | Documentación local | `README.md` + `GETTINGSTARTED.md` |

### 1.2 Solicitado adicionalmente por el cliente (fuera del enunciado original)

- Arranque *plug and play*: un único comando (`./start.sh` / `start.ps1`) que valida Docker, verifica puertos libres (con alternativa automática), construye, levanta, espera el healthcheck y abre la app.
- Swagger/OpenAPI con ejemplos y valores por defecto en cada campo.
- POO + SOLID + KISS + YAGNI.
- Pruebas automatizadas.
- CRUD completo (listar, consultar, crear, actualizar, eliminar, restaurar) para franquicias, sucursales y productos.
- Soft delete con retención de 30 días y purga automática.
- Panel de administración web con bitácora de cambios (estilo Django admin).
- **Internacionalización** español/inglés: rutas localizadas, `es_name` obligatorio y `en_name` opcional, *fallback* a español y vista de traducciones faltantes.
- **Caché Redis** con monitoreo (métricas Micrometer, RedisInsight, `redis-cli`).
- **Actualizaciones en tiempo real** (Server-Sent Events sobre Redis Pub/Sub) y panel con indicador "En vivo".
- **Control de concurrencia del stock** con operaciones atómicas de MongoDB (movimientos relativos) y bloqueo optimista (`ETag` / `If-Match`).
- **Documentación de monitoreo y datos**: inspección de MongoDB (Mongo Express, `mongosh`, Compass) y de Redis (RedisInsight, `redis-cli`) en `GETTINGSTARTED.md`.
- Gradle wrapper (sin requerir Gradle instalado).
- Versionado `MAYOR.MINOR.FIX` y ramas `feat/`, `fix/`, `doc/` con la versión en el nombre.
- Código autodocumentado; comentarios solo para el "por qué".

### 1.3 Valor agregado propuesto (no detallado en ningún lado)

- Errores en formato RFC 9457 (`ProblemDetail`) localizados, con códigos coherentes: 400 validación, 404 no existe, 409 conflicto.
- Unicidad de nombres por idioma (sin distinguir mayúsculas) entre registros activos: franquicia global, sucursal dentro de su franquicia, producto dentro de su sucursal.
- Borrado en cascada lógico: eliminar una franquicia elimina lógicamente sus sucursales y productos con la misma marca de tiempo; restaurar revierte la cascada.
- Purga física por índice TTL de MongoDB (`expireAfterSeconds` configurable, 30 días por defecto, sobre `deletedAt`), sin cron propio.
- Desempate determinista en AC7: mayor stock y, ante empate, nombre ascendente. Sucursales sin productos no aparecen.
- Panel protegido con Spring Security (usuario/clave por variables de entorno); la API pública queda abierta como pide el enunciado.
- Actuator `health`/`info`/`metrics` para healthcheck de Docker, versión y métricas de caché.
- Resiliencia: si Redis falla, la API sigue sirviendo desde MongoDB y `/actuator/health` permanece `UP`.
- Auditoría de movimientos de stock rechazados (`STOCK_REJECTED`).
- CI en GitHub Actions (build + tests).
- `CHANGELOG.md` (Keep a Changelog).

## 2. Decisiones de arquitectura

| Decisión | Elección | Motivo |
|----------|----------|--------|
| Stack | WebFlux + Reactive Mongo + Redis reactivo | Cumple el plus reactivo de extremo a extremo, sin bloqueos |
| Modelo | 3 colecciones (`franchises`, `branches`, `products`) con referencias | KISS: TTL por documento, consultas e índices simples; un documento embebido haría difícil el soft delete y la purga por nivel |
| Capas | `api` → `service` → `domain` (+ `admin`, `audit`, `cache`, `event`, `i18n`, `config`) | Capas claras sin la ceremonia de hexagonal completa (YAGNI) |
| SOLID | Controladores delgados, un servicio por agregado, dependencias por interfaz, DTOs inmutables (`record`), mapeo aislado | SRP / DIP / ISP |
| Auditoría | `AuditLogService` invocado desde los servicios en cada mutación (CREATE, UPDATE, DELETE, RESTORE, STOCK_REJECTED) con cambios antes/después | Una sola fuente para API y panel |
| Panel | Thymeleaf reactivo en `/admin` | Sin frontend aparte (KISS) |
| i18n | Campos `es_name` / `en_name`, idioma tomado de la ruta, `es` como base y *fallback* | Sin framework de traducción (YAGNI) |
| Stock | `findAndModify` condicional para movimientos; `@Version` + `If-Match` para valores absolutos | Atomicidad en un solo documento, válida con varias instancias y sin bloqueos en memoria |
| Caché | Cache-aside en Redis (detalle de franquicia y top de stock), evicción en cada mutación | MongoDB sigue siendo la fuente de verdad; si Redis cae, se lee de MongoDB |
| Tiempo real | SSE sobre Redis Pub/Sub, con *fallback* local en una sola instancia | Cada instancia emite todos los eventos |
| Pruebas | Unitarias (Mockito + StepVerifier), slice `@WebFluxTest`, integración con Testcontainers (se omiten si no hay Docker) | Pirámide de pruebas |

## 3. Modelo de datos

```
Franchise { id, es_name, en_name?, createdAt, updatedAt, deletedAt? }
Branch    { id, franchiseId, es_name, en_name?, createdAt, updatedAt, deletedAt? }
Product   { id, franchiseId, branchId, es_name, en_name?, stock>=0, version, createdAt, updatedAt, deletedAt? }
AuditLog  { id, timestamp, actor, action, entityType, entityId, entityName, changes }
```

## 4. Flujo de trabajo y versiones

Versionado SemVer `MAYOR.MINOR.FIX`. Las ramas se nombran `tipo/x.y.z/titulo-descriptivo` con `tipo` en `feat`, `fix` o `doc`. No se usan tags de git.

Integración: la rama se crea desde `develop`, se fusiona en `develop` con `--no-ff` y el release fusiona `develop` en `master` subiendo la versión en `build.gradle.kts`.

| Versión | Rama(s) | Contenido |
|---------|---------|-----------|
| 0.1.0 | `doc/0.1.0/technical-plan`, `feat/0.1.0/project-bootstrap`, `feat/0.1.0/franchise-crud-api`, `feat/0.1.0/terraform-atlas` | Plan, base del proyecto, API CRUD con i18n y stock atómico, Terraform |
| 0.1.1 | `fix/0.1.1/apprunner-image-platform` | Imagen `linux/amd64` para App Runner |
| 0.2.0 | `feat/0.2.0/docker-plug-and-play` | Dockerfile, compose, `start.sh`/`start.ps1` |
| 0.3.0 | `feat/0.3.0/admin-panel` | Panel, papelera, bitácora, seguridad |
| 0.3.1 | `fix/0.3.1/optimistic-lock-conflict` | `409` en conflictos de bloqueo optimista |
| 0.4.0 | `feat/0.4.0/redis-cache` | Caché Redis y métricas |
| 0.5.0 | `feat/0.5.0/realtime-events` | Eventos en tiempo real (SSE) |
| 0.5.1 | `fix/0.5.1/redis-optional-health` | Redis opcional en el health |
| 1.0.0 | `doc/1.0.0/readme-gettingstarted` | README, GETTINGSTARTED, CHANGELOG, CI |
