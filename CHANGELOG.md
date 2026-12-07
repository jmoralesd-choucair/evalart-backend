# Changelog

Todos los cambios relevantes del proyecto se documentan en este archivo.

El formato sigue [Keep a Changelog](https://keepachangelog.com/es-ES/1.1.0/) y el proyecto usa [Versionado Semántico](https://semver.org/lang/es/) `MAYOR.MINOR.FIX`. Cada versión se desarrolla en una rama `tipo/x.y.z/titulo-descriptivo`.

## [1.2.5] - Captura de la cabecera Location corregida

Rama: `fix/1.2.5/clean-location-screenshot`

### Fixed
- La captura `docs/images/31-curl-02-location.png` mostraba secuencias de hipervínculo de terminal (OSC 8) emitidas por curl en la cabecera `Location`; se regeneró desde la misma salida real con esas secuencias filtradas.

## [1.2.4] - Conteo de pruebas corregido

Rama: `fix/1.2.4/readme-test-count`

### Fixed
- Conteo de pruebas del README actualizado a 191 (83 unitarias, 29 de capa web y 79 de integración); se elimina la mención a pruebas parametrizadas, que no existen.

## [1.2.3] - Ejecución manual del CI

Rama: `fix/1.2.3/ci-manual-dispatch`

### Fixed
- El workflow de CI admite `workflow_dispatch`, por lo que se puede ejecutar manualmente desde la pestaña Actions de GitHub.

## [1.2.2] - Documentación en tercera persona impersonal

Rama: `doc/1.2.2/impersonal-documentation-style`

### Changed
- Documentación reescrita en tercera persona impersonal (`README.md`, `GETTINGSTARTED.md`, `CHANGELOG.md`, `docs/PLAN.md` e `infra/terraform/README.md`): sin tuteo, imperativos dirigidos al lector ni posesivos de segunda persona. Se conservan comandos, URLs, imágenes y enlaces internos.

## [1.2.1] - Guía visual paso a paso

Rama: `doc/1.2.1/readme-visual-guide`

### Added
- Sección «Guía visual paso a paso» en el README con capturas reales (`docs/images/`) de cada flujo: clonar, prerrequisitos, `.env`, `start.sh` (incluido el caso de puerto ocupado), Swagger UI, API con `curl`, concurrencia de stock, tiempo real (SSE), panel de administración (con y sin login), Mongo Express y `mongosh`, Redis y métricas (incluido el *fallback* sin Redis), pruebas, ejecución sin Docker, `stop.sh`, validación de Terraform y uso de `start.ps1` / `stop.ps1`.
- Tabla de variables de `.env` y comandos de despliegue de Terraform listados como texto.

### Notes
- No se ejecutaron `terraform plan`/`apply`, el envío a ECR ni App Runner (requieren credenciales propias de Atlas y AWS), ni `start.ps1`/`stop.ps1` (sin PowerShell); el README lo indica y los documenta como texto. La pantalla de términos de RedisInsight no se aceptó: su aceptación corresponde a cada usuario.

## [1.2.0] - Página «Base de datos» en el panel

Rama: `feat/1.2.0/admin-database-view`

### Added
- `/admin/database`: conteos totales, activos y en papelera por colección, índices con el TTL legible y tamaños (`collStats`, `n/d` si falla).
- Visor de documentos de solo lectura `/admin/database/mongo/{coleccion}` (lista blanca de `franchises`, `branches`, `products` y `audit_logs`; el resto responde 404) con los últimos 20 documentos, filtro de eliminados y búsqueda por `_id`.
- Sección Redis: estado, claves `franchises:*` listadas con `SCAN` (tipo, TTL restante, tamaño), visor del JSON cacheado y contadores de aciertos, fallos, tasa de aciertos y evicciones. Sin Redis se muestra «Redis no disponible — sirviendo desde MongoDB».
- Botón «Vaciar caché» (`FranchiseCache.flush`): borra solo `franchises:*` y registra una entrada `PURGE` de tipo `Cache` en la bitácora.
- Tarjeta de herramientas externas con `app.admin.tools.mongo-express-url` y `app.admin.tools.redisinsight-url` (`MONGO_EXPRESS_PUBLIC_URL`, `REDISINSIGHT_PUBLIC_URL`); `docker-compose.yml` las apunta a los puertos elegidos por `start.sh`.
- Tarjeta «Base de datos» en el panel inicial y textos es/en.

## [1.1.0] - Panel de administración de acceso abierto

Rama: `feat/1.1.0/admin-open-access`

### Added
- `app.admin.auth-enabled` (`ADMIN_AUTH_ENABLED`, por defecto `false`): el panel se sirve sin login y la cabecera muestra la insignia "Acceso abierto / Open access". Con `true` se conserva el login con `ADMIN_USERNAME` / `ADMIN_PASSWORD`.
- Actor de auditoría por canal: el usuario autenticado, `panel` para peticiones anónimas al panel y `api` para la API (`ActorChannelFilter` escribe el canal en el contexto de Reactor).
- `MONGO_EXPRESS_BASICAUTH` (por defecto `false`) para activar la autenticación básica de Mongo Express.
- Terraform `aws-app-runner`: variable `admin_auth_enabled` (por defecto `true`, porque el despliegue es público).

### Changed
- `/admin/login` redirige a `/admin` mientras la autenticación está desactivada.
- `start.sh` y `start.ps1` muestran "acceso abierto" o las credenciales según corresponda.
- La protección CSRF de los formularios del panel se mantiene activa en ambos modos.

## [1.0.0] - Documentación

Rama: `doc/1.0.0/readme-gettingstarted`

### Added
- `README.md` con características, criterios de aceptación y puntos extra, arquitectura, referencia de la API, concurrencia del stock, i18n, pruebas y flujo de trabajo.
- `GETTINGSTARTED.md` con arranque con un comando, recorrido con `curl`, Swagger, panel de administración, tiempo real y monitoreo de MongoDB y Redis.
- `CHANGELOG.md`.
- Workflow de GitHub Actions (`.github/workflows/ci.yml`) que ejecuta `./gradlew build`.

### Changed
- `docs/PLAN.md` actualizado: Gradle en lugar de Maven, ramas y versiones reales y requerimientos adicionales del cliente.

## [0.5.1] - Redis opcional en el health

Rama: `fix/0.5.1/redis-optional-health`

### Fixed
- `/actuator/health` permanece `UP` cuando Redis no está disponible; Redis se muestra como detalle con modo `fallback-mongodb`.
- Tras un fallo de Redis, la aplicación lo omite durante `app.cache.retry-after` (30 s por defecto) antes de volver a intentarlo.

## [0.5.0] - Tiempo real

Rama: `feat/0.5.0/realtime-events`

### Added
- Eventos de cambio (`EntityChangedEvent`) publicados tras cada escritura mediante `ChangeEventPublisher`.
- Transporte por Redis Pub/Sub (canal `franchises:events`) con *fallback* local cuando Redis no está disponible.
- Endpoints SSE: `/api/v1/es/eventos`, `/api/v1/en/events` y, por franquicia, `/api/v1/es/franquicias/{franchiseId}/eventos` y `/api/v1/en/franchises/{franchiseId}/events`, con latido cada 15 s.
- Componentes de salud de Redis y MongoDB en `/actuator/health`.
- Pruebas de extremo a extremo de eventos con y sin Redis.

## [0.4.0] - Caché Redis

Rama: `feat/0.4.0/redis-cache`

### Added
- Dependencia de Redis reactivo y configuración de caché (`app.cache.*`, `REDIS_HOST`, `REDIS_PORT`).
- `FranchiseCache` (cache-aside) para el detalle de franquicia y el top de stock, con evicción en cada mutación.
- Métricas `franchises.cache.requests` (`result=hit|miss`, `cache=detail|top-stock`) y `franchises.cache.evictions`; endpoint `metrics` de Actuator.
- Pruebas con Redis real (Testcontainers) y con Redis inaccesible.

### Changed
- Si Redis falla, las lecturas se sirven desde MongoDB sin interrumpir la petición.

## [0.3.1] - Conflicto de bloqueo optimista

Rama: `fix/0.3.1/optimistic-lock-conflict`

### Fixed
- Los conflictos de bloqueo optimista responden `409` en lugar de `500`.

## [0.3.0] - Panel de administración

Rama: `feat/0.3.0/admin-panel`

### Added
- Panel web (Thymeleaf) en `/admin`: panel de control, CRUD de franquicias, sucursales y productos, papelera con días restantes, bitácora de auditoría con filtros y vista de traducciones faltantes.
- Seguridad con Spring Security para `/admin` (`ADMIN_USERNAME` / `ADMIN_PASSWORD`); la API sigue siendo pública.
- Atribución de la bitácora al usuario autenticado.
- Panel disponible en español e inglés y actualización en vivo con `EventSource`.

## [0.2.0] - Docker plug and play

Rama: `feat/0.2.0/docker-plug-and-play`

### Added
- `Dockerfile` multi-stage con JAR por capas, usuario no root y healthcheck.
- `docker-compose.yml` con aplicación, MongoDB, Redis, Mongo Express y RedisInsight.
- `start.sh` / `start.ps1`: validan Docker, buscan puertos libres, construyen, esperan el healthcheck, imprimen las URLs y abren Swagger (`--no-browser`).
- `stop.sh` / `stop.ps1` con opción `--purge` / `-Purge`.
- `.env.example`.

## [0.1.1] - Imagen para App Runner

Rama: `fix/0.1.1/apprunner-image-platform`

### Fixed
- La imagen se construye para `linux/amd64`, la única plataforma que ejecuta AWS App Runner.

## [0.1.0] - API base

Ramas: `doc/0.1.0/technical-plan`, `feat/0.1.0/project-bootstrap`, `feat/0.1.0/franchise-crud-api`, `feat/0.1.0/terraform-atlas`

### Added
- Planeación técnica (`docs/PLAN.md`).
- Proyecto Spring Boot 4.1.3 con Java 21, Gradle wrapper, WebFlux y MongoDB reactivo.
- Dominio con franquicias, sucursales y productos, borrado lógico, restauración en cascada e índices TTL (retención configurable, 30 días por defecto).
- CRUD completo con rutas en español e inglés, nombres `es_name` / `en_name` con *fallback* a español y unicidad por idioma.
- Consulta del producto con más stock por sucursal, con desempate determinista.
- Control de concurrencia del stock: movimientos relativos atómicos que nunca dejan el stock negativo y actualización absoluta con `ETag` / `If-Match`.
- Auditoría de cada mutación, incluidos los movimientos rechazados (`STOCK_REJECTED`).
- Errores RFC 9457 localizados (`ProblemDetail`).
- Swagger UI con ejemplos y valores por defecto, en grupos `es` y `en`.
- Pruebas unitarias, de capa web e integración con Testcontainers.
- Terraform: clúster MongoDB Atlas M0 y servicio AWS App Runner con ECR (`infra/terraform`, `infra/deploy-aws.sh`).
