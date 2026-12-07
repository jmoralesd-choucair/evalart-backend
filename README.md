# Franchises API

API REST reactiva para gestionar **franquicias, sucursales y productos** (con control de stock), construida con Spring Boot 4.1.3, Java 21, WebFlux y MongoDB reactivo. Incluye caché en Redis, actualizaciones en tiempo real (SSE), panel de administración web con bitácora de cambios, internacionalización español/inglés, arranque con un solo comando mediante Docker e infraestructura como código con Terraform.

- Guía de instalación y uso paso a paso: [GETTINGSTARTED.md](GETTINGSTARTED.md)
- Planeación técnica: [docs/PLAN.md](docs/PLAN.md)
- Historial de versiones: [CHANGELOG.md](CHANGELOG.md)
- Despliegue en la nube: [infra/terraform/README.md](infra/terraform/README.md)

## Tabla de contenidos

1. [Características](#características)
2. [Criterios de aceptación](#criterios-de-aceptación--cómo-se-cumple)
3. [Puntos extra del enunciado](#puntos-extra-del-enunciado)
4. [Requerimientos adicionales del cliente](#requerimientos-adicionales-del-cliente)
5. [Valor agregado](#valor-agregado)
6. [Arquitectura](#arquitectura)
7. [Referencia de la API](#referencia-de-la-api)
8. [Formato de errores](#formato-de-errores)
9. [Control de concurrencia del stock](#control-de-concurrencia-del-stock)
10. [Internacionalización](#internacionalización-i18n)
11. [Borrado lógico y purga](#borrado-lógico-y-purga-ttl)
12. [Pruebas](#pruebas)
13. [Inicio rápido](#inicio-rápido)
14. [Estructura del proyecto](#estructura-del-proyecto)
15. [Flujo de trabajo y versionado](#flujo-de-trabajo-y-versionado)
16. [Limitaciones conocidas](#limitaciones-conocidas)

## Características

- CRUD completo de franquicias, sucursales y productos, con rutas en **español** (`/api/v1/es/...`) e **inglés** (`/api/v1/en/...`) que comparten los mismos controladores.
- Consulta del **producto con más stock por sucursal** de una franquicia, con desempate determinista.
- **Stock seguro bajo concurrencia**: movimientos relativos atómicos (nunca negativo) y actualización absoluta con bloqueo optimista (`ETag` / `If-Match`).
- **Borrado lógico** con cascada, restauración y purga automática a los 30 días mediante índices TTL de MongoDB.
- **Caché Redis** (cache-aside) para el detalle de franquicia y el top de stock, con métricas Micrometer y *fallback* automático a MongoDB si Redis falla: la aplicación sigue respondiendo, `/actuator/health` permanece `UP` (Redis aparece como detalle con modo `fallback-mongodb`) y, tras un fallo, se omite Redis durante `app.cache.retry-after` (30 s por defecto) antes de reintentar.
- **Tiempo real** con Server-Sent Events: cualquier cambio (sobre todo de stock) llega de inmediato a los clientes conectados, incluso con varias instancias (Redis Pub/Sub).
- **Panel de administración** (`/admin`) con papelera, bitácora de auditoría, vista de traducciones faltantes, página **Base de datos** (conteos, índices con TTL, visor de documentos de solo lectura y estado de la caché Redis con botón para vaciarla) e indicador "En vivo". Es de **acceso abierto por defecto** (*plug and play*); el login es opcional con `ADMIN_AUTH_ENABLED=true`.
- **Swagger UI** con ejemplos y valores por defecto, en dos grupos (`es` y `en`).
- Errores en formato **RFC 9457** (`application/problem+json`) localizados.
- **Docker plug and play**: `./start.sh` o `.\start.ps1` levanta aplicación, MongoDB, Redis y herramientas de inspección.
- **Terraform**: clúster MongoDB Atlas M0 y servicio AWS App Runner.

## Criterios de aceptación → cómo se cumple

Todas las rutas existen en español y en inglés. La base es `/api/v1/es` o `/api/v1/en`.

| # | Criterio | Ruta en español | Ruta en inglés |
|---|----------|-----------------|----------------|
| AC1 | Proyecto Spring Boot | Spring Boot 4.1.3, Java 21, Gradle (`./gradlew`) | igual |
| AC2 | Agregar franquicia | `POST /api/v1/es/franquicias` | `POST /api/v1/en/franchises` |
| AC3 | Agregar sucursal a una franquicia | `POST /api/v1/es/franquicias/{franchiseId}/sucursales` | `POST /api/v1/en/franchises/{franchiseId}/branches` |
| AC4 | Agregar producto a una sucursal | `POST /api/v1/es/franquicias/{franchiseId}/sucursales/{branchId}/productos` | `POST /api/v1/en/franchises/{franchiseId}/branches/{branchId}/products` |
| AC5 | Eliminar producto de una sucursal | `DELETE /api/v1/es/franquicias/{franchiseId}/sucursales/{branchId}/productos/{productId}` | `DELETE /api/v1/en/franchises/{franchiseId}/branches/{branchId}/products/{productId}` |
| AC6 | Modificar stock de un producto | `PATCH .../productos/{productId}/stock` (absoluto) y `POST .../productos/{productId}/stock/movimientos` (relativo, atómico) | `PATCH .../products/{productId}/stock` y `POST .../products/{productId}/stock/movements` |
| AC7 | Producto con más stock por sucursal de una franquicia | `GET /api/v1/es/franquicias/{franchiseId}/productos-mayor-stock` | `GET /api/v1/en/franchises/{franchiseId}/top-stock-products` |
| AC8 | Persistencia (base de datos en la nube) | MongoDB: contenedor local en Docker y MongoDB Atlas (M0) en la nube con Terraform | igual |

## Puntos extra del enunciado

| Punto extra | Cómo se cumple |
|-------------|----------------|
| Docker | [`Dockerfile`](Dockerfile) multi-stage (JAR por capas, usuario no root, healthcheck) y [`docker-compose.yml`](docker-compose.yml) |
| Programación reactiva | Spring WebFlux + Spring Data MongoDB Reactive + Redis reactivo (Reactor), sin llamadas bloqueantes |
| Actualizar nombre de franquicia | `PATCH /api/v1/es/franquicias/{franchiseId}` · `PATCH /api/v1/en/franchises/{franchiseId}` |
| Actualizar nombre de sucursal | `PATCH /api/v1/es/franquicias/{franchiseId}/sucursales/{branchId}` · `PATCH /api/v1/en/franchises/{franchiseId}/branches/{branchId}` |
| Actualizar nombre de producto | `PATCH .../productos/{productId}` · `PATCH .../products/{productId}` |
| Infraestructura como código | Terraform en [`infra/terraform`](infra/terraform): `atlas/` (clúster M0, usuario, acceso de red) y `aws-app-runner/` (ECR, IAM, App Runner) |
| Despliegue en la nube | Scripts y guía en [`infra/terraform/README.md`](infra/terraform/README.md) y [`infra/deploy-aws.sh`](infra/deploy-aws.sh). Requiere credenciales propias de Atlas y AWS |

## Requerimientos adicionales del cliente

| Requerimiento | Implementación |
|---------------|----------------|
| Arranque *plug and play* con un comando y verificación de puertos | `./start.sh` / `.\start.ps1`: valida Docker, busca puertos libres automáticamente, construye, espera el healthcheck y abre Swagger |
| Swagger con ejemplos y valores por defecto | springdoc con `@Schema` en cada campo; grupos `es` y `en` |
| SOLID, KISS, YAGNI | Controladores delgados, servicios por agregado, DTO inmutables (`record`), dependencias por interfaz (`ChangeEventPublisher`, `ActorProvider`) |
| Pruebas automatizadas | Unitarias, de capa web e integración con Testcontainers ([ver Pruebas](#pruebas)) |
| CRUD completo, borrado lógico de 30 días y panel tipo Django admin con bitácora | Listar, consultar, crear, actualizar, eliminar y restaurar; TTL de 30 días; panel Thymeleaf en `/admin` con bitácora de auditoría |
| i18n es/en con rutas localizadas, *fallback* a español y vista de traducciones faltantes | Rutas `/es/...` y `/en/...`, `es_name` obligatorio y `en_name` opcional, vista `/admin/translations` |
| Gradle wrapper | `./gradlew` incluido; no se requiere Gradle instalado |
| Monitoreo de caché Redis | Métricas `franchises.cache.requests` y `franchises.cache.evictions`, RedisInsight y `redis-cli` |
| Actualizaciones en tiempo real | SSE (`/eventos` y `/events`) y panel de administración con `EventSource` |
| Control de concurrencia del stock con operaciones atómicas | `findAndModify` condicional de MongoDB (ver [concurrencia](#control-de-concurrencia-del-stock)) |

## Valor agregado

- Errores **RFC 9457** (`ProblemDetail`) coherentes: 400 validación, 404 inexistente, 409 conflicto (nombre duplicado, stock insuficiente, versión desactualizada, restaurar con padre eliminado).
- **Unicidad de nombres por idioma** entre registros activos: franquicia global, sucursal dentro de su franquicia, producto dentro de su sucursal.
- **Cascada lógica y restauración**: eliminar una franquicia elimina lógicamente sus sucursales y productos con el mismo `deletedAt`; restaurar revierte solo lo que se eliminó en esa operación.
- **Purga física por índice TTL** de MongoDB, sin tareas programadas propias.
- **Desempate determinista** en el top de stock: mayor stock y, ante empate, nombre ascendente.
- **Seguridad del panel** con Spring Security: abierto por defecto y con login opt-in (`ADMIN_AUTH_ENABLED=true`, usuario y clave por variables de entorno). La protección CSRF de los formularios del panel está siempre activa; la API es pública y sin CSRF, como pide el enunciado. La bitácora atribuye los cambios al usuario, a `panel` (acceso abierto) o a `api`.
- **Actuator**: `health`, `info` y `metrics`; versión de compilación expuesta.
- **Auditoría** de cada mutación, incluidos los movimientos de stock rechazados (`STOCK_REJECTED`).
- **CI** en GitHub Actions (`.github/workflows/ci.yml`): `./gradlew build` en cada push a `develop`/`master` y en cada pull request.

## Arquitectura

### Capas y paquetes

```mermaid
flowchart TD
    Client["Clientes (curl, Swagger UI, navegador)"]

    subgraph app["com.evalart.franchises"]
        direction TB
        subgraph web["Entrada"]
            api["api<br/>controller · dto · mapper · error"]
            admin["admin<br/>web · view · form (Thymeleaf)"]
        end
        subgraph core["Núcleo"]
            service["service<br/>Franchise · Branch · Product<br/>TranslationAuditService"]
            domain["domain<br/>model · repository · exception"]
            i18n["i18n<br/>Language · Translatable"]
        end
        subgraph support["Soporte"]
            audit["audit<br/>AuditLogService · ActorProvider"]
            cache["cache<br/>FranchiseCache"]
            event["event<br/>ChangeEventPublisher · ChangeEventStream"]
            config["config<br/>Mongo (índices) · OpenAPI · Security"]
        end
    end

    Mongo[("MongoDB<br/>fuente de verdad")]
    Redis[("Redis<br/>caché + Pub/Sub")]

    Client --> api
    Client --> admin
    api --> service
    admin --> service
    service --> domain
    service --> audit
    service --> cache
    service --> event
    api -. "SSE" .-> event
    admin -. "SSE (EventSource)" .-> api
    domain --> Mongo
    audit --> Mongo
    cache --> Redis
    event --> Redis
```

Regla de dependencias: `api` y `admin` dependen de `service`; `service` depende de `domain` y de los componentes de soporte; nada en `domain` conoce a las capas superiores. El idioma solo afecta al mapeo de respuestas y a los mensajes, no a la lógica de negocio.

### Modelo de datos

```mermaid
erDiagram
    FRANCHISE ||--o{ BRANCH : tiene
    BRANCH ||--o{ PRODUCT : tiene
    FRANCHISE ||--o{ PRODUCT : "referencia directa"

    FRANCHISE {
        string id
        string es_name
        string en_name
        instant createdAt
        instant updatedAt
        instant deletedAt
    }
    BRANCH {
        string id
        string franchiseId
        string es_name
        string en_name
        instant deletedAt
    }
    PRODUCT {
        string id
        string franchiseId
        string branchId
        string es_name
        string en_name
        int stock
        long version
        instant deletedAt
    }
    AUDIT_LOG {
        string id
        instant timestamp
        string actor
        string action
        string entityType
        string entityId
        string entityName
        map changes
    }
```

Tres colecciones con referencias (`franchises`, `branches`, `products`) más `audit_logs`. Cada colección de entidades tiene un índice TTL `deletedAt_ttl` sobre `deletedAt`; además hay índices en `branches(franchiseId)`, `products(branchId)`, `products(franchiseId)`, `audit_logs(timestamp desc)` y `audit_logs(entityType, entityId)`.

### Por qué MongoDB y Redis

- **MongoDB**: el modelo jerárquico franquicia → sucursal → producto se ajusta a documentos; `findAndModify` permite operaciones atómicas sobre un único documento (clave para el stock); los índices TTL resuelven la purga de 30 días sin código adicional; Atlas ofrece un nivel gratuito (M0) para el despliegue en la nube. No se eligieron MySQL ni DynamoDB: el primero exigiría un modelo relacional con migraciones sin aportar ventajas para este dominio, y el segundo carece de consultas agregadas y de TTL con la flexibilidad requerida para este caso.
- **Redis**: solo es caché y bus de eventos; MongoDB sigue siendo la fuente de verdad. Acelera las lecturas más costosas (detalle con sucursales y productos, y top de stock) y distribuye los eventos en tiempo real entre instancias mediante Pub/Sub.
- **WebFlux**: el acceso a MongoDB y Redis es no bloqueante, y las conexiones SSE de larga duración son baratas porque no consumen un hilo cada una. Cumple además el punto extra de programación reactiva.

## Referencia de la API

Base: `/api/v1`. Reemplaza `{...}` por los identificadores reales. Documentación interactiva en `/swagger-ui.html` (selector de grupo `es` / `en`).

| Método | Ruta en español | Ruta en inglés | Descripción |
|--------|-----------------|----------------|-------------|
| `GET` | `/es/franquicias` | `/en/franchises` | Lista las franquicias activas |
| `POST` | `/es/franquicias` | `/en/franchises` | Crea una franquicia (`201` + `Location`) |
| `GET` | `/es/franquicias/{franchiseId}` | `/en/franchises/{franchiseId}` | Detalle con sucursales y productos (cacheado) |
| `PATCH` | `/es/franquicias/{franchiseId}` | `/en/franchises/{franchiseId}` | Actualiza los nombres |
| `DELETE` | `/es/franquicias/{franchiseId}` | `/en/franchises/{franchiseId}` | Borrado lógico en cascada (`204`) |
| `POST` | `/es/franquicias/{franchiseId}/restaurar` | `/en/franchises/{franchiseId}/restore` | Restaura la franquicia y lo eliminado junto con ella |
| `GET` | `/es/franquicias/{franchiseId}/productos-mayor-stock` | `/en/franchises/{franchiseId}/top-stock-products` | Producto con más stock por sucursal (cacheado) |
| `GET` | `/es/franquicias/{franchiseId}/sucursales` | `/en/franchises/{franchiseId}/branches` | Lista las sucursales |
| `POST` | `/es/franquicias/{franchiseId}/sucursales` | `/en/franchises/{franchiseId}/branches` | Crea una sucursal |
| `GET` | `/es/franquicias/{franchiseId}/sucursales/{branchId}` | `/en/franchises/{franchiseId}/branches/{branchId}` | Detalle con productos |
| `PATCH` | `/es/franquicias/{franchiseId}/sucursales/{branchId}` | `/en/franchises/{franchiseId}/branches/{branchId}` | Actualiza los nombres |
| `DELETE` | `/es/franquicias/{franchiseId}/sucursales/{branchId}` | `/en/franchises/{franchiseId}/branches/{branchId}` | Borrado lógico (cascada a productos) |
| `POST` | `.../sucursales/{branchId}/restaurar` | `.../branches/{branchId}/restore` | Restaura la sucursal |
| `GET` | `.../sucursales/{branchId}/productos` | `.../branches/{branchId}/products` | Lista los productos |
| `POST` | `.../sucursales/{branchId}/productos` | `.../branches/{branchId}/products` | Crea un producto (`stock` por defecto `0`) |
| `GET` | `.../productos/{productId}` | `.../products/{productId}` | Detalle; incluye `version` y cabecera `ETag` |
| `PATCH` | `.../productos/{productId}` | `.../products/{productId}` | Actualiza los nombres |
| `PATCH` | `.../productos/{productId}/stock` | `.../products/{productId}/stock` | Fija el stock absoluto; acepta `If-Match` |
| `POST` | `.../productos/{productId}/stock/movimientos` | `.../products/{productId}/stock/movements` | Movimiento relativo atómico (`{"delta": -20}`) |
| `DELETE` | `.../productos/{productId}` | `.../products/{productId}` | Borrado lógico del producto |
| `POST` | `.../productos/{productId}/restaurar` | `.../products/{productId}/restore` | Restaura el producto |
| `GET` | `/es/eventos` | `/en/events` | SSE: todos los cambios |
| `GET` | `/es/franquicias/{franchiseId}/eventos` | `/en/franchises/{franchiseId}/events` | SSE: cambios de una franquicia |

Otros puntos de entrada:

| Ruta | Descripción |
|------|-------------|
| `/swagger-ui.html` · `/v3/api-docs` | Swagger UI y especificación OpenAPI |
| `/actuator/health` · `/actuator/info` · `/actuator/metrics` | Salud, versión y métricas |
| `/admin` | Panel de administración (abierto por defecto; requiere login con `ADMIN_AUTH_ENABLED=true`) |

**Cuerpos de petición.** Franquicias, sucursales y renombrado de productos: `{"es_name": "...", "en_name": "..."}` (`es_name` obligatorio, `en_name` opcional, máximo 100 caracteres). Creación de producto: además `"stock"` (opcional, por defecto `0`, entre `0` y `1000000`). Stock absoluto: `{"stock": 40}`. Movimiento: `{"delta": -20}` (distinto de `0`, valor absoluto máximo `1000000`).

**Respuestas.** Cada entidad incluye `id`, `name` (resuelto en el idioma de la ruta, con *fallback* a español), `es_name`, `en_name` (puede ser `null`) y fechas. Los productos incluyen además `stock` y `version`. El top de stock devuelve `{branchId, branchName, productId, productName, stock}` ordenado por nombre de sucursal.

**`ETag` / `If-Match`.** `GET` y `PATCH` de producto devuelven `ETag: "<version>"`. Si `PATCH .../stock` incluye `If-Match: "<version>"` y el producto cambió entretanto, responde `409`. Sin `If-Match` la escritura sigue siendo atómica pero la última gana.

**Eventos SSE.** `Content-Type: text/event-stream`; el campo `event` es la acción (`CREATE`, `UPDATE`, `DELETE`, `RESTORE`), el `id` es el identificador del evento y `data` es un JSON con `eventId`, `occurredAt`, `action`, `entityType`, `entityId`, `franchiseId`, `branchId`, `name`, `es_name`, `en_name` y `stock`. Cada 15 segundos se envía un comentario `heartbeat` para que los proxies no cierren la conexión.

```bash
curl -N -H 'Accept: text/event-stream' http://localhost:8080/api/v1/en/events
```

## Formato de errores

Los errores usan `application/problem+json` (RFC 9457) con `title` y `detail` en el idioma de la ruta.

Stock insuficiente en español (`POST /api/v1/es/.../stock/movimientos` con `{"delta": -20}`):

```json
{
  "title": "Conflicto",
  "status": 409,
  "detail": "Stock insuficiente: solo quedan 15 unidades disponibles y se solicitaron 20.",
  "available": 15,
  "requested": 20,
  "instance": "/api/v1/es/franquicias/{franchiseId}/sucursales/{branchId}/productos/{productId}/stock/movimientos"
}
```

El mismo error en inglés (`POST /api/v1/en/.../stock/movements`):

```json
{
  "title": "Conflict",
  "status": 409,
  "detail": "Insufficient stock: only 15 units available, 20 requested.",
  "available": 15,
  "requested": 20,
  "instance": "/api/v1/en/franchises/{franchiseId}/branches/{branchId}/products/{productId}/stock/movements"
}
```

Otros casos: validación (`400`, con un mapa `errors` campo → mensaje), JSON mal formado (`400`), recurso inexistente (`404`), nombre duplicado, restauración con padre eliminado y versión desactualizada con `If-Match` (`409`, con `currentStock` y `currentVersion`), y error interno (`500`, sin traza).

## Control de concurrencia del stock

El stock **nunca** puede quedar negativo ni superar `1.000.000`, aunque haya usuarios simultáneos y varias instancias de la aplicación. No se usan bloqueos en memoria: la atomicidad la garantiza MongoDB sobre un único documento.

**Movimientos relativos** (`.../stock/movimientos`, `.../stock/movements`). Cada movimiento es un `findAndModify` condicional: para un `delta` negativo, la condición exige `stock >= -delta`, y la actualización aplica `$inc` sobre `stock` y `version`. Si el filtro no coincide no se modifica nada y la API responde `409` con `available` y `requested`. Los movimientos rechazados quedan en la bitácora con la acción `STOCK_REJECTED`.

Ejemplo con stock inicial de **100**:

| Orden | Movimiento | Resultado | Stock final |
|-------|-----------|-----------|-------------|
| 1 | `-80` | 200 OK | 20 |
| 2 | `-20` | 200 OK | 0 |
| 3 | `-5` | **409** (`available` = 0) | 0 |

Con otro orden de llegada, partiendo de 100: `-80` (queda 20), `-5` (queda 15) y `-20` es rechazado con `available` = 15; el stock se mantiene en 15. Gana quien llega primero y nadie sobrescribe a otro.

**Fijar un valor absoluto** (`PATCH .../stock`). El producto tiene un campo `version`. Con `If-Match: "<version>"` la escritura solo ocurre si la versión coincide; si no, `409` con `currentStock` y `currentVersion`. Así dos usuarios que editan a partir de una lectura obsoleta no se pisan.

**Prueba de carga.** Hay una prueba de integración con Testcontainers que lanza 50 movimientos de `-3` en paralelo sobre un stock de 100: exactamente 33 tienen éxito, 17 son rechazados y el stock final es 1.

## Internacionalización (i18n)

- Idiomas: `es` (base y *fallback*) y `en`.
- Cada entidad tiene `es_name` (**obligatorio**) y `en_name` (**opcional**). El stock no se traduce.
- El idioma de la respuesta se toma de la ruta (`/api/v1/es/...` o `/api/v1/en/...`). No existen rutas mixtas como `/api/v1/es/franchises`.
- El campo `name` devuelve el nombre en el idioma de la ruta; si `en_name` falta o está vacío, devuelve el español.
- La unicidad (409) se evalúa por idioma entre registros activos del mismo ámbito: `es_name` siempre y `en_name` solo si se informa.
- Los mensajes de error y de validación y el panel de administración se localizan con `messages.properties` (es) y `messages_en.properties` (en).
- El header `Location` de las respuestas `201` usa el mismo conjunto de rutas de la petición.
- El panel incluye la vista **Traducciones** (`/admin/translations`) con las entidades activas sin `en_name`, que se puede completar allí mismo.

## Borrado lógico y purga (TTL)

- Eliminar marca `deletedAt`; las lecturas normales excluyen los registros eliminados.
- Eliminar una franquicia elimina sus sucursales y productos activos con el **mismo** `deletedAt`; eliminar una sucursal hace lo mismo con sus productos. Restaurar devuelve solo los hijos con esa misma marca de tiempo, de modo que lo eliminado antes de forma individual permanece eliminado.
- Restaurar un hijo cuyo padre está eliminado, o cuyo nombre ya lo usa un registro activo, responde `409`.
- La retención se configura con `SOFT_DELETE_RETENTION` (por defecto `30d`). Se crea un índice TTL `deletedAt_ttl` con `expireAfterSeconds` equivalente en las tres colecciones al arrancar; si cambia la retención, el índice se recrea. MongoDB ignora los documentos sin `deletedAt`.
- La papelera del panel muestra los días restantes antes de la purga.

## Pruebas

```bash
./gradlew test      # solo pruebas
./gradlew build     # compila, prueba y empaqueta
```

Las pruebas de integración usan Testcontainers (MongoDB y Redis), por lo que **requieren Docker en ejecución**; si no hay Docker se omiten. En total hay **145 pruebas** (`@Test`):

| Tipo | Ubicación | Qué cubre |
|------|-----------|-----------|
| Unitarias de servicio | `service`, `audit`, `i18n`, `cache`, `event` | Reglas de negocio con Mockito y `StepVerifier`, reloj fijo, unicidad por idioma, *fallback* de traducción, caché (acierto, fallo, evicción, Redis caído), flujo de eventos |
| De capa web (`@WebFluxTest`) | `api.controller` | Ambos conjuntos de rutas, validación, códigos HTTP, errores localizados, `ETag`/`If-Match`, SSE |
| De integración | `integration` | Flujos completos contra MongoDB real: AC2 a AC7, cascada y restauración, índices TTL, panel de administración y seguridad, escenarios de stock (incluida la carga concurrente), caché con Redis real y con Redis inaccesible, eventos en tiempo real con y sin Redis |
| Panel | `admin.view` | Mapeo de bitácora, paginación y formato de la página Base de datos |

## Inicio rápido

Requisitos: Docker (con Compose v2). Un solo comando:

```bash
./start.sh          # Linux / macOS (en Windows: .\start.ps1)
```

Construye la imagen, levanta todos los servicios, espera a que la aplicación esté sana, imprime las URLs y abre Swagger. Detalle completo, credenciales, monitoreo de MongoDB y Redis y solución de problemas en [GETTINGSTARTED.md](GETTINGSTARTED.md).

| Servicio | URL por defecto |
|----------|-----------------|
| Swagger UI | http://localhost:8080/swagger-ui.html |
| Panel de administración | http://localhost:8080/admin |
| Mongo Express | http://localhost:8081 |
| RedisInsight | http://localhost:5540 |

Si un puerto está ocupado, el script elige el siguiente libre y muestra las URLs reales al terminar.

## Estructura del proyecto

```text
.
├── .github/workflows/ci.yml        CI: ./gradlew build
├── build.gradle.kts                Build Gradle (Kotlin DSL)
├── gradlew, gradlew.bat, gradle/   Gradle wrapper
├── Dockerfile                      Imagen multi-stage (JAR por capas)
├── docker-compose.yml              app, mongo, redis, mongo-express, redisinsight
├── .env.example                    Variables de entorno de ejemplo
├── start.sh, stop.sh               Arranque y parada (Linux/macOS)
├── start.ps1, stop.ps1             Arranque y parada (Windows)
├── docs/PLAN.md                    Planeación técnica
├── infra/
│   ├── deploy-aws.sh               Despliegue encadenado Atlas + ECR + App Runner
│   └── terraform/
│       ├── atlas/                  Clúster MongoDB Atlas M0
│       └── aws-app-runner/         ECR, IAM y App Runner
└── src/
    ├── main/
    │   ├── java/com/evalart/franchises/
    │   │   ├── api/                controller, dto, mapper, error
    │   │   ├── admin/              web, view, form (panel)
    │   │   ├── service/            lógica de negocio
    │   │   ├── domain/             model, repository, exception
    │   │   ├── audit/              bitácora y proveedor de actor
    │   │   ├── cache/              FranchiseCache (Redis)
    │   │   ├── event/              eventos de cambio y SSE
    │   │   ├── i18n/               idiomas y nombres traducibles
    │   │   └── config/             Mongo, OpenAPI, seguridad, propiedades
    │   └── resources/
    │       ├── application.yml
    │       ├── messages.properties, messages_en.properties
    │       ├── templates/admin/    vistas Thymeleaf
    │       └── static/admin/       CSS y JS (en vivo)
    └── test/java/                  pruebas unitarias, de capa web e integración
```

## Flujo de trabajo y versionado

Versionado **SemVer `MAYOR.MINOR.FIX`**. Las ramas llevan la versión: `tipo/x.y.z/titulo-descriptivo`, con `tipo` en `feat`, `fix` o `doc` (por ejemplo `feat/0.4.0/redis-cache`). No se usan tags de git.

```mermaid
%%{init: {'gitGraph': {'mainBranchName': 'master'}}}%%
gitGraph
    commit id: "inicio"
    branch develop
    checkout develop
    branch feat/0.4.0/redis-cache
    checkout feat/0.4.0/redis-cache
    commit id: "cambios"
    checkout develop
    merge feat/0.4.0/redis-cache id: "merge --no-ff"
    checkout master
    merge develop id: "release + bump de versión"
```

1. Crear la rama desde `develop`.
2. Integrarla en `develop` con `git merge --no-ff`.
3. Release: fusionar `develop` en `master` subiendo la versión en `build.gradle.kts`.

Commits con [Conventional Commits](https://www.conventionalcommits.org/) (`feat:`, `fix:`, `docs:`, `test:`, `build:`, `ci:`, `chore:`).

| Versión | Rama | Contenido |
|---------|------|-----------|
| 0.1.0 | `doc/0.1.0/technical-plan`, `feat/0.1.0/project-bootstrap`, `feat/0.1.0/franchise-crud-api`, `feat/0.1.0/terraform-atlas` | Plan, base del proyecto, API CRUD con i18n y stock atómico, Terraform |
| 0.1.1 | `fix/0.1.1/apprunner-image-platform` | Imagen `linux/amd64` para App Runner |
| 0.2.0 | `feat/0.2.0/docker-plug-and-play` | Docker y arranque con un comando |
| 0.3.0 | `feat/0.3.0/admin-panel` | Panel de administración |
| 0.3.1 | `fix/0.3.1/optimistic-lock-conflict` | `409` en conflictos de bloqueo optimista |
| 0.4.0 | `feat/0.4.0/redis-cache` | Caché Redis |
| 0.5.0 | `feat/0.5.0/realtime-events` | Eventos en tiempo real (SSE) |
| 0.5.1 | `fix/0.5.1/redis-optional-health` | Redis opcional en el health |
| 1.0.0 | `doc/1.0.0/readme-gettingstarted` | Documentación |
| 1.1.0 | `feat/1.1.0/admin-open-access` | Panel y Mongo Express abiertos por defecto, autenticación opcional |
| 1.2.0 | `feat/1.2.0/admin-database-view` | Página «Base de datos» en el panel |

Detalle en [CHANGELOG.md](CHANGELOG.md).

## Limitaciones conocidas

- **Caché cache-aside**: existe una ventana de carrera. Si una lectura carga datos de MongoDB justo antes de una escritura y guarda en Redis después de la evicción, esa entrada obsoleta puede servirse hasta que expire el TTL (`CACHE_TTL`, 10 minutos por defecto).
- **MongoDB local de un solo nodo**: el contenedor no es un *replica set*; no hay alta disponibilidad ni transacciones multidocumento (no se necesitan: las operaciones críticas son de un solo documento).
- **RedisInsight**: en el primer arranque muestra la pantalla de aceptación de la EULA; hay que aceptarla en el navegador.
- **Despliegue en la nube no automatizado por CI/CD**: el workflow de GitHub Actions solo compila y prueba; el despliegue con Terraform se ejecuta manualmente y requiere credenciales propias de Atlas y AWS. El estado de Terraform es local.
- **Panel y Mongo Express abiertos por defecto**: cualquiera con acceso a la red puede modificar datos. Fuera de un entorno local activa `ADMIN_AUTH_ENABLED=true` y `MONGO_EXPRESS_BASICAUTH=true` y cambia las credenciales por defecto (`admin` / `admin12345`).
