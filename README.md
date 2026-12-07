# Franchises API

API REST reactiva para gestionar **franquicias, sucursales y productos** (con control de stock), construida con Spring Boot 4.1.3, Java 21, WebFlux y MongoDB reactivo. Incluye caché en Redis, actualizaciones en tiempo real (SSE), panel de administración web con bitácora de cambios, internacionalización español/inglés, arranque con un solo comando mediante Docker e infraestructura como código con Terraform.

- Guía de instalación y uso paso a paso: [GETTINGSTARTED.md](GETTINGSTARTED.md)
- Guía visual con capturas de cada flujo: [Guía visual paso a paso](#guía-visual-paso-a-paso)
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
14. [Guía visual paso a paso](#guía-visual-paso-a-paso)
15. [Estructura del proyecto](#estructura-del-proyecto)
16. [Flujo de trabajo y versionado](#flujo-de-trabajo-y-versionado)
17. [Limitaciones conocidas](#limitaciones-conocidas)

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

Base: `/api/v1`. Los valores `{...}` se reemplazan por los identificadores reales. Documentación interactiva en `/swagger-ui.html` (selector de grupo `es` / `en`).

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

Las pruebas de integración usan Testcontainers (MongoDB y Redis), por lo que **requieren Docker en ejecución**; si no hay Docker se omiten. En total hay **191 pruebas** (`@Test`): 83 unitarias, 29 de capa web y 79 de integración.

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

El script construye la imagen, levanta todos los servicios, espera a que la aplicación esté sana, imprime las URLs y abre Swagger. El detalle completo, credenciales, monitoreo de MongoDB y Redis y solución de problemas se encuentran en [GETTINGSTARTED.md](GETTINGSTARTED.md).

| Servicio | URL por defecto |
|----------|-----------------|
| Swagger UI | http://localhost:8080/swagger-ui.html |
| Panel de administración | http://localhost:8080/admin |
| Mongo Express | http://localhost:8081 |
| RedisInsight | http://localhost:5540 |

Si un puerto está ocupado, el script elige el siguiente libre y muestra las URLs reales al terminar. El recorrido completo con capturas está en la [Guía visual paso a paso](#guía-visual-paso-a-paso).

## Guía visual paso a paso

Recorrido con capturas de **cada flujo y proceso**: desde clonar el repositorio hasta el despliegue. Todas las capturas de consola provienen de ejecuciones reales de los comandos que se muestran (salida sin editar) y las de navegador son capturas reales de la aplicación en ejecución; los identificadores, fechas y puertos cambian en cada máquina.

> **Qué no se pudo ejecutar al preparar esta guía** (se documenta como texto, sin capturas de resultados):
> - `terraform plan` / `apply` / `destroy`, el envío de la imagen a ECR y el despliegue en App Runner: requieren credenciales propias de MongoDB Atlas y AWS. Sí se ejecutaron `init -backend=false`, `validate` y `fmt -check`, y el mensaje de protección de `infra/deploy-aws.sh` sin credenciales.
> - `start.ps1` / `stop.ps1`: no había PowerShell disponible; se documenta su uso como texto en el flujo 16.
> - RedisInsight: solo se muestra la pantalla inicial de términos (EULA). Aceptarla es decisión de cada usuario y no se automatizó; tras aceptarla en el navegador la base `franchises-redis` aparece registrada.
> - El resto de comandos de consola de las guías (incluido `./gradlew bootRun` sin Docker y `./gradlew test`) sí se ejecutaron.

Las variables `API`, `FID`, `BID` y `PID` de los ejemplos de `curl` se definen en los primeros pasos del flujo 6 y se reutilizan en la **misma terminal**.

<details open>
<summary><strong>1. Inicializar: clonar el repositorio</strong></summary>

**1.** Se clona el repositorio.

```bash
git clone https://github.com/sebasmd-projects/evalart-backend.git
```

![Salida de git clone](docs/images/01-clonar-repositorio.png)

**2.** Se entra al directorio y se revisa su contenido (Dockerfile, docker-compose.yml, scripts de arranque, infraestructura).

```bash
cd evalart-backend
ls -la
```

![Contenido del repositorio con ls -la](docs/images/02-clonar-ls.png)

**3.** Se revisan las ramas y el historial. Las ramas siguen el patrón `tipo/x.y.z/titulo` (ver [Flujo de trabajo y versionado](#flujo-de-trabajo-y-versionado)); `develop` es la rama de integración.

```bash
git branch -a
git log --oneline --graph -15
```

![Ramas e historial de git](docs/images/03-clonar-ramas.png)

</details>

<details open>
<summary><strong>2. Prerrequisitos</strong></summary>

**1.** Se verifican Docker y Compose v2 (obligatorios). Java 21 solo hace falta para ejecutar sin Docker o lanzar las pruebas desde la máquina local; no se necesita Gradle (se usa `./gradlew`).

```bash
docker --version
docker compose version
java -version
```

![Versiones de Docker, Compose y Java](docs/images/04-prerrequisitos.png)

</details>

<details>
<summary><strong>3. Configurar: variables de entorno (`.env`)</strong></summary>

**1.** Se copia el archivo de ejemplo. Es opcional: sin `.env` se usan los valores por defecto. El archivo `.env` está ignorado por git.

```bash
cp .env.example .env
ls -la .env
```

![Copia de .env.example a .env](docs/images/05-configurar-copiar-env.png)

**2.** Se revisan y ajustan las variables.

```bash
cat .env
```

![Contenido de .env](docs/images/06-configurar-cat-env.png)

| Variable | Valor por defecto | Para qué sirve |
|---|---|---|
| `APP_PORT` | `8080` | Puerto de la API, Swagger y el panel en la máquina local |
| `MONGO_PORT` | `27017` | Puerto de MongoDB (para Compass o `mongosh` desde el host) |
| `REDIS_PORT` | `6379` | Puerto de Redis |
| `MONGO_EXPRESS_PORT` | `8081` | Puerto de Mongo Express |
| `REDISINSIGHT_PORT` | `5540` | Puerto de RedisInsight |
| `ADMIN_AUTH_ENABLED` | `false` | `true` exige iniciar sesión en `/admin`; `false` deja el panel abierto |
| `MONGO_EXPRESS_BASICAUTH` | `false` | `true` exige usuario y clave en Mongo Express |
| `ADMIN_USERNAME` / `ADMIN_PASSWORD` | `admin` / `admin12345` | Credenciales del panel (solo con `ADMIN_AUTH_ENABLED=true`) |
| `MONGO_EXPRESS_USER` / `MONGO_EXPRESS_PASSWORD` | `admin` / `admin12345` | Credenciales de Mongo Express (solo con `MONGO_EXPRESS_BASICAUTH=true`) |
| `SOFT_DELETE_RETENTION` | `30d` | Días antes de la purga automática (índice TTL) |
| `JAVA_OPTS` | vacío | Opciones adicionales de la JVM |

</details>

<details>
<summary><strong>4. Arrancar la aplicación (`./start.sh`)</strong></summary>

**1.** Se arranca todo con un comando. El script verifica Docker, carga `.env`, busca puertos libres, construye y levanta los contenedores, espera el healthcheck e imprime las URLs. Sin `--no-browser` abre además Swagger UI en el navegador (con `open`, `xdg-open` o `cmd.exe`, según el sistema); aquí se usa `--no-browser` para que la captura sea reproducible. La primera vez descarga imágenes y compila, y puede tardar varios minutos; durante esa fase Docker muestra su propio progreso de construcción.

```bash
./start.sh --no-browser
```

![Salida de start.sh](docs/images/07-arrancar-start.png)

**2.** Se comprueba el estado de los servicios (`app`, `mongo`, `redis`, `mongo-express`, `redisinsight`).

```bash
docker compose ps
```

![docker compose ps](docs/images/08-arrancar-compose-ps.png)

**3.** **Puerto ocupado.** Si un puerto ya está en uso, el script avisa y elige el siguiente libre sin que dos servicios compartan puerto. Para la captura se ocupó el 8080 con otro proceso (`python3 -m http.server 8080`) antes de ejecutar de nuevo el script: la API quedó en el 8081 y Mongo Express pasó al 8082. Las URLs impresas al final son las reales.

```bash
./start.sh --no-browser
```

![start.sh con el puerto 8080 ocupado](docs/images/09-arrancar-puerto-ocupado.png)

Después se liberó el puerto, se detuvo el stack con `./stop.sh` y se volvió a arrancar normalmente; el resto de la guía usa los puertos por defecto.

</details>

<details>
<summary><strong>5. Swagger UI</strong></summary>

**1.** Se abre `http://localhost:8080/swagger-ui.html`. Arriba a la derecha está el selector de definición con los grupos **es** y **en** (aquí, el grupo `es`).

![Swagger UI con el grupo es](docs/images/20-swagger-landing-es.png)

**2.** Se cambia al grupo **en**: las rutas pasan a `/api/v1/en/...`.

![Swagger UI con el grupo en](docs/images/21-swagger-grupo-en.png)

**3.** Se despliega una operación (por ejemplo `POST /api/v1/en/franchises`): el cuerpo incluye un ejemplo y cada campo sus valores por defecto y restricciones; abajo se documentan las respuestas 201, 400 y 409.

![Ejemplo y esquema del cuerpo de POST franchises](docs/images/22-swagger-post-esquema.png)

**4.** **Try it out** → **Execute**: la respuesta real del servidor (`201`) con el curl equivalente, la URL y las cabeceras.

![Try it out ejecutado](docs/images/23-swagger-try-it-out.png)

**5.** Movimiento de stock que supera lo disponible: se rellenan `franchiseId`, `branchId`, `productId` y el cuerpo `{"delta": -50}` y la respuesta real es un `409` con `available` y `requested`.

![Movimiento de stock con respuesta 409](docs/images/24-swagger-movimiento-409.png)

</details>

<details>
<summary><strong>6. API con curl (paso a paso)</strong></summary>

**1.** Se crea una franquicia y se guarda su `id` (se requiere `jq`; si no está disponible, se copia el `id` de la respuesta).

```bash
API=http://localhost:8080/api/v1
FID=$(curl -s -X POST $API/es/franquicias -H 'Content-Type: application/json' \
  -d '{"es_name":"Hamburguesas El Corral","en_name":"El Corral Burgers"}' | jq -r .id)
echo $FID
```

![Crear franquicia](docs/images/30-curl-01-crear-franquicia.png)

**2.** Con `-i` se ve el `201 Created` y la cabecera `Location` que apunta al recurso nuevo (en la misma familia de rutas de la petición).

```bash
curl -si -X POST $API/es/franquicias -H 'Content-Type: application/json' \
  -d '{"es_name":"Pizzería Napoli","en_name":"Napoli Pizza"}'
```

![Cabecera Location en la respuesta 201](docs/images/31-curl-02-location.png)

**3.** Se agrega una sucursal.

```bash
BID=$(curl -s -X POST $API/es/franquicias/$FID/sucursales -H 'Content-Type: application/json' \
  -d '{"es_name":"Sucursal Centro","en_name":"Downtown Branch"}' | jq -r .id)
echo $BID
```

![Crear sucursal](docs/images/32-curl-03-sucursal.png)

**4.** Se agrega un producto con stock inicial 100.

```bash
PID=$(curl -s -X POST $API/es/franquicias/$FID/sucursales/$BID/productos -H 'Content-Type: application/json' \
  -d '{"es_name":"Hamburguesa Clásica","en_name":"Classic Burger","stock":100}' | jq -r .id)
echo $PID
```

![Crear producto](docs/images/33-curl-04-producto.png)

**5.** Se agrega otro producto sin `en_name`: la respuesta lo devuelve como `null` y `name` cae al español.

```bash
curl -s -X POST $API/es/franquicias/$FID/sucursales/$BID/productos -H 'Content-Type: application/json' \
  -d '{"es_name":"Papas Fritas","stock":40}'
```

![Producto sin en_name](docs/images/33b-curl-04b-producto-sin-en.png)

**6.** Movimiento relativo y atómico: `-80` deja el stock en 20.

```bash
curl -s -X POST $API/es/franquicias/$FID/sucursales/$BID/productos/$PID/stock/movimientos \
  -H 'Content-Type: application/json' -d '{"delta":-80}'
```

![Movimiento de stock correcto](docs/images/34-curl-05-movimiento-ok.png)

**7.** Al pedir más de lo disponible, la API responde `409` con `available` y `requested` (mensaje en español). Los valores de `available` y `requested` dependen del stock del momento: en la captura el stock ya era 20 y se pidieron 50.

```bash
curl -s -X POST $API/es/franquicias/$FID/sucursales/$BID/productos/$PID/stock/movimientos \
  -H 'Content-Type: application/json' -d '{"delta":-50}'
```

![Stock insuficiente en español](docs/images/35-curl-06-movimiento-409-es.png)

**8.** `ETag`: la versión actual del producto viaja en la cabecera.

```bash
curl -si $API/es/franquicias/$FID/sucursales/$BID/productos/$PID | grep -i '^etag'
```

![Cabecera ETag](docs/images/36-curl-07-etag.png)

**9.** Fijar el stock absoluto con `If-Match` que coincide: `200` y la versión sube.

```bash
curl -s -X PATCH $API/es/franquicias/$FID/sucursales/$BID/productos/$PID/stock \
  -H 'Content-Type: application/json' -H 'If-Match: "1"' -d '{"stock":60}'
```

![PATCH de stock con If-Match correcto](docs/images/37-curl-08-if-match-ok.png)

**10.** Repetir con la versión desactualizada: `409` con `currentStock` y `currentVersion`.

```bash
curl -s -X PATCH $API/es/franquicias/$FID/sucursales/$BID/productos/$PID/stock \
  -H 'Content-Type: application/json' -H 'If-Match: "1"' -d '{"stock":10}'
```

![Conflicto de versión con If-Match](docs/images/38-curl-09-if-match-409.png)

**11.** Producto con más stock por sucursal.

```bash
curl -s $API/es/franquicias/$FID/productos-mayor-stock
```

![Top de stock por sucursal](docs/images/39-curl-10-top-stock.png)

**12.** Renombrar la franquicia.

```bash
curl -s -X PATCH $API/es/franquicias/$FID -H 'Content-Type: application/json' \
  -d '{"es_name":"Hamburguesas El Corral Colombia","en_name":"El Corral Burgers Colombia"}'
```

![Renombrar franquicia](docs/images/40-curl-11-renombrar.png)

**13.** Eliminar (borrado lógico, `204`), comprobar que ya no existe (`404`) y restaurar (`200`, vuelve con sus hijos).

```bash
curl -i -X DELETE $API/es/franquicias/$FID                       # 204
curl -s -o /dev/null -w '%{http_code}\n' $API/es/franquicias/$FID # 404
curl -s -X POST $API/es/franquicias/$FID/restaurar                # 200: vuelve con sus hijos
```

![Eliminar, 404 y restaurar](docs/images/41-curl-12-eliminar.png)

**14.** Ruta en inglés: `name` se resuelve en inglés y, si no hay `en_name`, cae al español (`Papas Fritas`).

```bash
curl -s $API/en/franchises/$FID/branches/$BID/products
```

![Listado de productos por la ruta en inglés](docs/images/42-curl-13-en-fallback.png)

**15.** El mismo error 409, ahora con el detalle en inglés.

```bash
curl -s -X POST $API/en/franchises/$FID/branches/$BID/products/$PID/stock/movements \
  -H 'Content-Type: application/json' -d '{"delta":-500}'      # 409 con el detalle en inglés
```

![Stock insuficiente en inglés](docs/images/43-curl-14-409-en.png)

</details>

<details>
<summary><strong>7. Concurrencia del stock</strong></summary>

Detalle técnico en [Control de concurrencia del stock](#control-de-concurrencia-del-stock). El resultado depende solo del orden de llegada y nunca deja el stock negativo.

**1.** **Escenario A** (stock 100): `-80`, `-20`, `-5`. Los dos primeros se aplican y el tercero se rechaza con `available` = 0.

```bash
BASE=$API/es/franquicias/$FID/sucursales/$BID/productos
PA=$(curl -s -X POST $BASE -H 'Content-Type: application/json' -d '{"es_name":"Escenario A","stock":100}' | jq -r .id)
for d in -80 -20 -5; do
  echo "delta $d"
  curl -s -w '\nHTTP %{http_code}\n' -X POST $BASE/$PA/stock/movimientos -H 'Content-Type: application/json' -d "{\"delta\":$d}"
done
curl -s $BASE/$PA | jq '{es_name, stock}'
```

![Escenario A](docs/images/50-concurrencia-escenario-a.png)

**2.** **Escenario B** (stock 100): `-80`, `-5`, `-20`. Ahora se rechaza el último con `available` = 15 y el stock se queda en 15.

```bash
BASE=$API/es/franquicias/$FID/sucursales/$BID/productos
PB=$(curl -s -X POST $BASE -H 'Content-Type: application/json' -d '{"es_name":"Escenario B","stock":100}' | jq -r .id)
for d in -80 -5 -20; do
  echo "delta $d"
  curl -s -w '\nHTTP %{http_code}\n' -X POST $BASE/$PB/stock/movimientos -H 'Content-Type: application/json' -d "{\"delta\":$d}"
done
curl -s $BASE/$PB | jq '{es_name, stock}'
```

![Escenario B](docs/images/51-concurrencia-escenario-b.png)

**3.** **50 movimientos de `-3` en paralelo** sobre un stock de 100: exactamente 33 respuestas `200` y 17 `409`; el stock final es 1 (100 − 33 × 3) y la versión 33.

```bash
BASE=$API/es/franquicias/$FID/sucursales/$BID/productos
PC=$(curl -s -X POST $BASE -H 'Content-Type: application/json' -d '{"es_name":"Prueba paralela","stock":100}' | jq -r .id)
seq 50 | xargs -P 50 -I{} curl -s -o /dev/null -w '%{http_code}\n' -X POST $BASE/$PC/stock/movimientos \
  -H 'Content-Type: application/json' -d '{"delta":-3}' | sort | uniq -c
curl -s $BASE/$PC | jq '{es_name, stock, version}'
```

![50 movimientos en paralelo](docs/images/52-concurrencia-paralelo.png)

</details>

<details>
<summary><strong>8. Tiempo real (SSE y panel en vivo)</strong></summary>

**1.** Se abre el flujo de eventos con `curl -N`. Llega un comentario `heartbeat` (cada 15 s) y, al mover el stock desde otra terminal, un evento `UPDATE` con `id`, `event` y `data`. Aquí todo se hace en una sola terminal: el flujo corre en segundo plano 20 s (`timeout`) y a los 3 s se envía el movimiento.

```bash
timeout 20 curl -N -H 'Accept: text/event-stream' $API/es/eventos &
sleep 3
curl -s -o /dev/null -w 'movimiento enviado: HTTP %{http_code}\n' -X POST $API/es/franquicias/$FID/sucursales/$BID/productos/$PID/stock/movimientos \
  -H 'Content-Type: application/json' -d '{"delta":-1}'
wait
```

![Flujo SSE con heartbeat y evento](docs/images/60-tiempo-real-sse.png)

**2.** En el panel, la página de productos de una sucursal muestra la insignia **En vivo** (la conexión de eventos está activa).

```text
http://localhost:8080/admin/franchises/<FID>/branches/<BID>
```

![Panel antes del cambio de stock](docs/images/61-panel-en-vivo-antes.png)

**3.** Tras un movimiento de stock hecho por la **API** (`delta` −4), la fila se actualiza y se resalta **sin recargar la página**: el stock de Hamburguesa Clásica pasó de 59 a 55.

![Panel después del cambio de stock](docs/images/62-panel-en-vivo-despues.png)

</details>

<details>
<summary><strong>9. Panel de administración</strong></summary>

El panel está en `http://localhost:8080/admin` y, por defecto, **abierto** (insignia «Acceso abierto»).

**1.** Panel: contadores de franquicias, sucursales y productos activos, papelera, traducciones faltantes, tamaño de la base y actividad reciente.

![Panel principal](docs/images/63-panel-dashboard.png)

**2.** Franquicias: listado con búsqueda y paginación.

![Listado de franquicias](docs/images/64-panel-franquicias.png)

**3.** Crear una franquicia: formulario (`Nombre (es)` obligatorio, `Name (en)` opcional)…

![Formulario de nueva franquicia](docs/images/65-panel-crear-franquicia-form.png)

**4.** …y mensaje de éxito tras guardar.

![Mensaje de éxito](docs/images/66-panel-crear-franquicia-exito.png)

**5.** Detalle de una franquicia con sus sucursales.

![Detalle de franquicia](docs/images/67-panel-franquicia-detalle.png)

**6.** Productos de una sucursal con su stock.

![Productos de la sucursal](docs/images/68-panel-sucursal-productos.png)

**7.** Movimiento de stock desde el panel (formulario «Aplicar» de la edición del producto): mensaje de éxito.

![Movimiento de stock exitoso](docs/images/69-panel-movimiento-exito.png)

**8.** Movimiento que supera el stock: mensaje de error (409) y la bitácora registra `STOCK_REJECTED`.

![Movimiento de stock rechazado](docs/images/70-panel-movimiento-409.png)

**9.** Fijar un stock absoluto con una versión desactualizada (otro usuario lo cambió mientras el formulario estaba abierto): conflicto de versión.

![Conflicto de versión](docs/images/71-panel-stock-version-conflicto.png)

**10.** Eliminar: antes de borrar se muestra el impacto en cascada (sucursales y productos afectados).

![Confirmación de eliminación con cascada](docs/images/72-panel-eliminar-cascada.png)

**11.** Mensaje tras eliminar.

![Franquicia eliminada](docs/images/73-panel-eliminar-exito.png)

**12.** Papelera: lo eliminado con su ubicación, fecha y **días restantes** antes de la purga (30 por defecto).

![Papelera](docs/images/74-panel-papelera.png)

**13.** Restaurar devuelve la franquicia y lo que se eliminó con ella.

![Restauración](docs/images/75-panel-restaurar.png)

**14.** Bitácora: cada cambio con actor (`panel`, `api` o el usuario), acción, entidad y cambios antes/después.

![Bitácora](docs/images/76-panel-bitacora.png)

**15.** Filtro por acción (aquí `STOCK_REJECTED`).

![Bitácora filtrada](docs/images/77-panel-bitacora-filtro.png)

**16.** Traducciones: las entidades sin `en_name`, con edición en línea (hay que abrir la pestaña Productos, Sucursales o Franquicias).

![Traducciones faltantes](docs/images/78-panel-traducciones.png)

**17.** Tras guardar un nombre en inglés, aparece el mensaje y baja el contador de faltantes.

![Traducción guardada](docs/images/79-panel-traducciones-guardado.png)

**18.** **Base de datos** (`/admin/database`): enlaces a las herramientas externas, conteos por colección, índices (con el TTL `deletedAt_ttl` de 30 días) y estado de la caché Redis con sus claves.

![Página Base de datos](docs/images/80-panel-base-de-datos.png)

**19.** Visor de documentos de solo lectura (`/admin/database/mongo/products`): últimos 20 documentos con filtro de eliminados y búsqueda por `_id`.

![Visor de documentos](docs/images/81-panel-visor-documentos.png)

**20.** Un clic en una clave de Redis muestra el JSON cacheado.

![Clave de Redis](docs/images/82-panel-redis-clave.png)

**21.** **Vaciar caché** borra solo las claves `franchises:*`, informa cuántas eliminó y deja una entrada `PURGE` en la bitácora.

![Caché vaciada](docs/images/83-panel-vaciar-cache.png)

**22.** Idioma: el selector **ES / EN** de la cabecera cambia todo el panel al inglés.

![Panel en inglés](docs/images/84-panel-idioma-en.png)

**Con autenticación activada** (opcional). Se reinicia solo el contenedor de la aplicación con la variable y luego se vuelve a `/admin`:

```bash
ADMIN_AUTH_ENABLED=true docker compose up -d app
```

**23.** Sin sesión, `/admin` redirige a la página de acceso (`admin` / `admin12345` por defecto).

![Página de login](docs/images/85-panel-login.png)

**24.** Tras iniciar sesión, la cabecera muestra el usuario y **Salir** (en lugar de «Acceso abierto»).

![Cabecera con sesión iniciada](docs/images/86-panel-con-sesion.png)

Para volver al acceso abierto: `docker compose up -d app` (sin la variable, o con `ADMIN_AUTH_ENABLED=false` en `.env`).

</details>

<details>
<summary><strong>10. MongoDB: Mongo Express y mongosh</strong></summary>

**1.** **Mongo Express** (`http://localhost:8081`, abierto por defecto): pantalla inicial con las bases de datos.

![Mongo Express: inicio](docs/images/120-mongo-express-inicio.png)

**2.** Se elige la base `franchises`: colecciones `franchises`, `branches`, `products` y `audit_logs`.

![Mongo Express: colecciones de franchises](docs/images/121-mongo-express-coleccion-lista.png)

**3.** Una colección (`products`) con sus documentos.

![Mongo Express: colección products](docs/images/122-mongo-express-coleccion.png)

**4.** Un documento concreto (`_id`, nombres, `stock`, `version`, fechas y `_class`).

![Mongo Express: documento](docs/images/123-mongo-express-documento.png)

**5.** **mongosh** dentro del contenedor. Conteos de productos activos y eliminados y franquicias activas (los nombres se guardan como `es_name` / `en_name`; `deletedAt: null` significa activo).

```bash
docker compose exec mongo mongosh franchises --quiet --eval 'db.products.countDocuments({ deletedAt: null }); db.products.countDocuments({ deletedAt: { $ne: null } }); db.franchises.find({ deletedAt: null }, { es_name: 1, en_name: 1 })'
```

![mongosh: conteos y franquicias activas](docs/images/100-mongo-activas-eliminadas.png)

**6.** Días que faltan para la purga automática (la retención por defecto es de 30 días; el `30` se ajusta si se cambia `SOFT_DELETE_RETENTION`). Aquí hay un producto eliminado hace instantes: `daysLeft` es 30.

```bash
docker compose exec mongo mongosh franchises --quiet --eval 'db.products.aggregate([
  { $match: { deletedAt: { $ne: null } } },
  { $project: {
      es_name: 1,
      deletedAt: 1,
      purgeAt: { $dateAdd: { startDate: "$deletedAt", unit: "day", amount: 30 } },
      daysLeft: { $dateDiff: {
        startDate: "$$NOW",
        endDate: { $dateAdd: { startDate: "$deletedAt", unit: "day", amount: 30 } },
        unit: "day" } } } }
])'
```

![mongosh: días hasta la purga](docs/images/101-mongo-dias-purga.png)

**7.** Bitácora: movimientos de stock rechazados (la captura limita a 2 resultados; la guía usa `.limit(5)`).

```bash
docker compose exec mongo mongosh franchises --quiet --eval 'db.audit_logs.find({ action: "STOCK_REJECTED" }, { timestamp: 1, action: 1, entityName: 1, changes: 1 }).sort({ timestamp: -1 }).limit(2)'
```

![mongosh: bitácora STOCK_REJECTED](docs/images/102-mongo-bitacora.png)

**8.** Índices: el TTL aparece como `expireAfterSeconds: 2592000` (30 días) en `deletedAt_ttl`.

```bash
docker compose exec mongo mongosh franchises --quiet --eval 'db.products.getIndexes()'
```

![mongosh: getIndexes con el TTL](docs/images/103-mongo-indices-ttl.png)

Para una sesión interactiva se usa `docker compose exec mongo mongosh franchises`. **MongoDB Compass**: la conexión se hace a `mongodb://localhost:27017/franchises` (no se capturó por ser una aplicación de escritorio).

</details>

<details>
<summary><strong>11. Redis: RedisInsight, redis-cli, métricas y fallback</strong></summary>

**1.** **RedisInsight** (`http://localhost:5540`): la primera vez muestra la pantalla de términos de uso (EULA). Su aceptación corresponde a cada usuario y debe hacerse en el navegador; no se aceptó en esta guía, por lo que no hay capturas de su navegador de claves. Tras aceptarla, la base `franchises-redis` se registra sola (si no aparece, se agrega con host `redis` y puerto `6379`).

![RedisInsight: pantalla de términos](docs/images/130-redisinsight-eula.png)

**2.** Con `redis-cli`: se leen dos endpoints (miss que llena la caché) y se listan las claves `franchises:*`.

```bash
curl -s $API/es/franquicias/$FID > /dev/null
curl -s $API/es/franquicias/$FID/productos-mayor-stock > /dev/null
docker compose exec redis redis-cli KEYS 'franchises:*'
```

![redis-cli KEYS](docs/images/110-redis-keys.png)

**3.** `TTL` (segundos restantes; 600 = 10 min) y `GET` del JSON cacheado.

```bash
docker compose exec redis redis-cli TTL franchises:detail:$FID
docker compose exec redis redis-cli GET franchises:detail:$FID
```

![redis-cli TTL y GET](docs/images/111-redis-ttl-get.png)

**4.** `INFO stats`: `keyspace_hits` y `keyspace_misses` de Redis.

```bash
curl -s $API/es/franquicias/$FID > /dev/null
docker compose exec redis redis-cli INFO stats | grep -E 'keyspace_(hits|misses)'
```

![redis-cli INFO stats](docs/images/112-redis-info-stats.png)

**5.** Métricas de la aplicación (aciertos, fallos y evicciones de la caché).

```bash
curl -s 'http://localhost:8080/actuator/metrics/franchises.cache.requests?tag=result:hit' | jq -c '{name, measurements}'
curl -s 'http://localhost:8080/actuator/metrics/franchises.cache.requests?tag=result:miss' | jq -c '{name, measurements}'
curl -s http://localhost:8080/actuator/metrics/franchises.cache.evictions | jq -c '{name, measurements}'
```

![Métricas de la caché](docs/images/113-metricas-cache.png)

**6.** Salud con Redis arriba: la caché está en modo `redis`.

```bash
curl -s http://localhost:8080/actuator/health | jq '.components.cache, .status'
```

![Health normal](docs/images/114-health-normal.png)

**7.** **Redis caído**: se detiene el contenedor y la aplicación sigue respondiendo desde MongoDB; `/actuator/health` permanece `UP` con el modo `fallback-mongodb`. Después se vuelve a iniciar Redis.

```bash
docker compose stop redis
curl -s $API/es/franquicias/$FID > /dev/null
curl -s http://localhost:8080/actuator/health | jq '.components.cache, .status'
curl -s -o /dev/null -w 'lectura de la API sin Redis: HTTP %{http_code}\n' $API/es/franquicias/$FID
docker compose start redis
```

![Health con Redis detenido](docs/images/115-health-redis-detenido.png)

</details>

<details>
<summary><strong>12. Pruebas</strong></summary>

**1.** Se ejecutan las pruebas (unitarias, de capa web e integración con Testcontainers; **requieren Docker en ejecución**). En la captura se usó `cleanTest test` para forzar la ejecución completa; con `./gradlew test` Gradle omite lo que no cambió. Resultado: `BUILD SUCCESSFUL`. Las líneas de registro de la aplicación intercaladas son el apagado de los contextos de prueba y la captura muestra el inicio y el final de la salida.

```bash
./gradlew cleanTest test
```

![Salida de gradlew test](docs/images/140-pruebas-gradle-test.png)

**2.** Informe HTML en `build/reports/tests/test/index.html` (aquí: 191 pruebas, 0 fallos, 100 % de éxito).

```text
# se abre el archivo en el navegador
build/reports/tests/test/index.html
```

![Informe HTML de pruebas](docs/images/141-pruebas-informe-html.png)

</details>

<details>
<summary><strong>13. Ejecución sin Docker (`./gradlew bootRun`)</strong></summary>

**1.** Se levantan solo MongoDB y Redis con Docker (aquí se detuvo antes el contenedor `app` para liberar el puerto 8080).

```bash
docker compose stop app
docker compose up -d mongo redis
docker compose ps
```

![Solo MongoDB y Redis](docs/images/160-sin-docker-infra.png)

**2.** Se arranca la aplicación con Gradle (JDK 21). La captura muestra el inicio y termina en la línea `Started FranchisesApplication`; para detenerla se usa `Ctrl+C`.

```bash
./gradlew bootRun
```

![gradlew bootRun](docs/images/161-sin-docker-bootrun.png)

**3.** Desde otra terminal, la API responde en el puerto 8080.

```bash
curl -s localhost:8080/actuator/health | jq -c '{status, mongo: .components.mongo.status, cache: .components.cache.details}'
curl -s $API/es/franquicias | jq -c '.[] | {es_name, en_name}'
```

![Health y listado desde la aplicación sin Docker](docs/images/162-sin-docker-curl.png)

</details>

<details>
<summary><strong>14. Detener</strong></summary>

**1.** Detener conservando los datos.

```bash
./stop.sh
```

![stop.sh](docs/images/90-detener-stop.png)

**2.** Detener y **borrar los volúmenes** (MongoDB, Redis y RedisInsight): empezar de cero.

```bash
./stop.sh --purge
```

![stop.sh --purge](docs/images/91-detener-purge.png)

**3.** Se comprueba que no queda ningún contenedor del proyecto.

```bash
docker compose ps -a
```

![docker compose ps -a](docs/images/92-detener-ps-a.png)

</details>

<details>
<summary><strong>15. Despliegue (Terraform: Atlas + AWS App Runner)</strong></summary>

> **Alcance.** Se ejecutaron `init -backend=false`, `validate`, `fmt -check` y el mensaje de protección de `deploy-aws.sh`. **No se ejecutaron** `terraform plan`, `apply`, `destroy`, el `docker push` a ECR ni el despliegue en App Runner, porque requieren credenciales propias de MongoDB Atlas y AWS (y generan costos en AWS). Los comandos exactos para hacerlo se listan como texto al final.

**1.** Atlas: inicializar sin backend.

```bash
terraform -chdir=infra/terraform/atlas init -backend=false
```

![terraform init (atlas)](docs/images/150-terraform-atlas-init.png)

**2.** Atlas: validar y comprobar el formato.

```bash
terraform -chdir=infra/terraform/atlas validate
terraform -chdir=infra/terraform/atlas fmt -check && echo "fmt: sin cambios pendientes"
```

![terraform validate y fmt (atlas)](docs/images/151-terraform-atlas-validate.png)

**3.** App Runner: inicializar sin backend.

```bash
terraform -chdir=infra/terraform/aws-app-runner init -backend=false
```

![terraform init (aws-app-runner)](docs/images/152-terraform-apprunner-init.png)

**4.** App Runner: validar y comprobar el formato.

```bash
terraform -chdir=infra/terraform/aws-app-runner validate
terraform -chdir=infra/terraform/aws-app-runner fmt -check && echo "fmt: sin cambios pendientes"
```

![terraform validate y fmt (aws-app-runner)](docs/images/153-terraform-apprunner-validate.png)

**5.** Variables: se copia cada `terraform.tfvars.example` a `terraform.tfvars` y se completa (`atlas_org_id`, etc.). Las claves y contraseñas **no** se escriben en el archivo: se exportan como `TF_VAR_*`.

```bash
cp infra/terraform/atlas/terraform.tfvars.example infra/terraform/atlas/terraform.tfvars
cp infra/terraform/aws-app-runner/terraform.tfvars.example infra/terraform/aws-app-runner/terraform.tfvars
cat infra/terraform/atlas/terraform.tfvars.example
cat infra/terraform/aws-app-runner/terraform.tfvars.example
```

![Archivos terraform.tfvars.example](docs/images/154-terraform-tfvars-example.png)

**6.** `infra/deploy-aws.sh` sin credenciales: se detiene de inmediato con un mensaje claro.

```bash
./infra/deploy-aws.sh
```

![deploy-aws.sh sin credenciales](docs/images/155-deploy-aws-sin-credenciales.png)

**Comandos de despliegue (no ejecutados en esta guía).** Resumen de [infra/terraform/README.md](infra/terraform/README.md):

```bash
# Credenciales (propias)
export TF_VAR_atlas_public_key="..."
export TF_VAR_atlas_private_key="..."
export TF_VAR_admin_password="una-clave-de-12+-caracteres"
# AWS: aws configure, o variables AWS_*

# 1. Atlas (se completa atlas_org_id en terraform.tfvars)
cd infra/terraform/atlas
terraform init
terraform plan
terraform apply

# 2. Repositorio ECR
cd ../aws-app-runner
export TF_VAR_mongodb_uri="$(terraform -chdir=../atlas output -raw mongodb_uri)"
terraform init
terraform apply -target=aws_ecr_repository.this

# 3. Imagen linux/amd64 (desde la raíz del repo)
ECR_URL="$(terraform -chdir=infra/terraform/aws-app-runner output -raw ecr_repository_url)"
REGION=us-east-1
aws ecr get-login-password --region "$REGION" | docker login --username AWS --password-stdin "${ECR_URL%%/*}"
docker build --platform linux/amd64 -t "$ECR_URL:latest" .
docker push "$ECR_URL:latest"

# 4. App Runner y verificación
cd infra/terraform/aws-app-runner
terraform apply
URL="$(terraform output -raw service_url)"
curl "$URL/actuator/health"    # {"status":"UP"}

# Atajo que encadena los pasos 1 a 4
./infra/deploy-aws.sh

# Destruir
cd infra/terraform/aws-app-runner && terraform destroy
cd ../atlas && terraform destroy
```

El despliegue en App Runner activa el login del panel por defecto (`admin_auth_enabled = true`) porque es público en internet.

</details>

<details>
<summary><strong>16. Windows (PowerShell, solo documentado)</strong></summary>

> En esta guía **no se pudo ejecutar** `start.ps1` ni `stop.ps1` (no había PowerShell disponible), por lo que no hay capturas. Hacen lo mismo que sus equivalentes de Bash y los parámetros son `-NoBrowser` y `-Purge`.

```powershell
.\start.ps1               # verifica Docker, puertos, construye, espera el health, imprime URLs y abre Swagger
.\start.ps1 -NoBrowser     # sin abrir el navegador
.\stop.ps1                # detiene y conserva los datos
.\stop.ps1 -Purge          # detiene y borra los volúmenes
```

Si PowerShell bloquea la ejecución de scripts, se habilita solo para la sesión actual con `Set-ExecutionPolicy -Scope Process -ExecutionPolicy Bypass`. Para `.env`: `Copy-Item .env.example .env`. Los pasos de curl funcionan igual con `curl.exe` (con `curl.exe`, no con el alias `curl`) o desde WSL/Git Bash.

</details>

Detalle ampliado de cada flujo: [GETTINGSTARTED.md](GETTINGSTARTED.md).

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
| 1.2.1 | `doc/1.2.1/readme-visual-guide` | Guía visual paso a paso con capturas |

Detalle en [CHANGELOG.md](CHANGELOG.md).

## Limitaciones conocidas

- **Caché cache-aside**: existe una ventana de carrera. Si una lectura carga datos de MongoDB justo antes de una escritura y guarda en Redis después de la evicción, esa entrada obsoleta puede servirse hasta que expire el TTL (`CACHE_TTL`, 10 minutos por defecto).
- **MongoDB local de un solo nodo**: el contenedor no es un *replica set*; no hay alta disponibilidad ni transacciones multidocumento (no se necesitan: las operaciones críticas son de un solo documento).
- **RedisInsight**: en el primer arranque muestra la pantalla de aceptación de la EULA; hay que aceptarla en el navegador.
- **Despliegue en la nube no automatizado por CI/CD**: el workflow de GitHub Actions solo compila y prueba; el despliegue con Terraform se ejecuta manualmente y requiere credenciales propias de Atlas y AWS. El estado de Terraform es local.
- **Panel y Mongo Express abiertos por defecto**: cualquiera con acceso a la red puede modificar datos. Fuera de un entorno local se deben activar `ADMIN_AUTH_ENABLED=true` y `MONGO_EXPRESS_BASICAUTH=true` y cambiar las credenciales por defecto (`admin` / `admin12345`).
