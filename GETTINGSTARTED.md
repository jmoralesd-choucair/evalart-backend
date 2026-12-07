# Guía de inicio

Esta guía recorre el camino desde cero hasta tener la API funcionando, probarla con `curl` y Swagger, explorar el panel de administración, observar los cambios en tiempo real e inspeccionar MongoDB y Redis. La visión general del proyecto se encuentra en el [README](README.md).

## Contenido

1. [Prerrequisitos](#prerrequisitos)
2. [Arranque con un comando](#arranque-con-un-comando)
3. [Servicios, URLs y credenciales](#servicios-urls-y-credenciales)
4. [Primeros pasos con curl](#primeros-pasos-con-curl)
5. [Swagger UI](#swagger-ui)
6. [Panel de administración](#panel-de-administración)
7. [Tiempo real](#tiempo-real)
8. [Monitoreo y datos](#monitoreo-y-datos)
9. [Ejecución sin Docker](#ejecución-sin-docker)
10. [Pruebas](#pruebas)
11. [Solución de problemas](#solución-de-problemas)
12. [Despliegue en la nube](#despliegue-en-la-nube)

## Prerrequisitos

- **Docker Desktop** (Windows/macOS) o **Docker Engine** (Linux) con **Docker Compose v2** (`docker compose version` debe responder).
- Opcional, solo para ejecutar sin Docker o lanzar las pruebas desde la máquina local: **JDK 21**. No es necesario instalar Gradle (se usa el wrapper `./gradlew`).
- Opcional: `jq` para extraer identificadores en los ejemplos de `curl`.

## Arranque con un comando

```bash
./start.sh            # Linux / macOS
```

```powershell
.\start.ps1           # Windows (PowerShell)
```

Opciones: `--no-browser` (`-NoBrowser` en PowerShell) para no abrir el navegador, y `-h`/`--help` en el script de Bash.

Qué hace, paso a paso:

1. **Verifica Docker**: que exista el comando, que el daemon responda y que Compose v2 esté disponible; si falta algo, muestra cómo resolverlo.
2. **Carga `.env`** si existe (para personalizar valores se copia [`.env.example`](.env.example) a `.env`).
3. **Verifica los puertos del host** (`APP_PORT` 8080, `MONGO_PORT` 27017, `REDIS_PORT` 6379, `MONGO_EXPRESS_PORT` 8081, `REDISINSIGHT_PORT` 5540). Si uno está ocupado, el script usa automáticamente el siguiente libre y lo avisa; dos servicios nunca reciben el mismo puerto.
4. **Construye y levanta** los contenedores con `docker compose up -d --build` (la primera vez descarga imágenes y compila; puede tardar varios minutos).
5. **Espera el healthcheck** de `/actuator/health` hasta 240 s (configurable con `HEALTH_TIMEOUT`); si no responde, imprime los últimos logs de la aplicación y termina con error.
6. **Imprime las URLs y credenciales** de todos los servicios.
7. **Abre Swagger UI** en el navegador (salvo `--no-browser`).

Para detener:

```bash
./stop.sh             # detiene los contenedores y conserva los datos
./stop.sh --purge     # además elimina los volúmenes (borra MongoDB, Redis y RedisInsight)
```

En Windows: `.\stop.ps1` y `.\stop.ps1 -Purge`.

## Servicios, URLs y credenciales

Los valores corresponden a los puertos por defecto; el script imprime los reales al terminar.

| Servicio | URL / acceso | Credenciales por defecto |
|----------|--------------|--------------------------|
| API en español | http://localhost:8080/api/v1/es/franquicias | pública |
| API en inglés | http://localhost:8080/api/v1/en/franchises | pública |
| Swagger UI | http://localhost:8080/swagger-ui.html | pública |
| Panel de administración | http://localhost:8080/admin | acceso abierto (con `ADMIN_AUTH_ENABLED=true`: `admin` / `admin12345`) |
| Actuator | http://localhost:8080/actuator/health · `/actuator/metrics` | pública |
| Mongo Express | http://localhost:8081 | acceso abierto (con `MONGO_EXPRESS_BASICAUTH=true`: `admin` / `admin12345`) |
| RedisInsight | http://localhost:5540 | sin login |
| MongoDB (Compass) | `mongodb://localhost:27017/franchises` | sin autenticación |
| Redis (`redis-cli`) | `localhost:6379` | sin autenticación |

Variables que se pueden sobrescribir (en `.env` o en el entorno antes de ejecutar el script):

| Variable | Por defecto | Efecto |
|----------|-------------|--------|
| `APP_PORT` | `8080` | Puerto de la API en el host |
| `MONGO_PORT` | `27017` | Puerto de MongoDB en el host |
| `REDIS_PORT` | `6379` | Puerto de Redis en el host |
| `MONGO_EXPRESS_PORT` | `8081` | Puerto de Mongo Express |
| `REDISINSIGHT_PORT` | `5540` | Puerto de RedisInsight |
| `ADMIN_AUTH_ENABLED` | `false` | `true` exige inicio de sesión en el panel `/admin`; `false` lo deja abierto |
| `ADMIN_USERNAME` / `ADMIN_PASSWORD` | `admin` / `admin12345` | Credenciales del panel (solo con `ADMIN_AUTH_ENABLED=true`) |
| `MONGO_EXPRESS_BASICAUTH` | `false` | `true` exige usuario y clave en Mongo Express |
| `MONGO_EXPRESS_USER` / `MONGO_EXPRESS_PASSWORD` | `admin` / `admin12345` | Credenciales de Mongo Express (solo con `MONGO_EXPRESS_BASICAUTH=true`) |
| `MONGO_EXPRESS_PUBLIC_URL` / `REDISINSIGHT_PUBLIC_URL` | `http://localhost:<puerto>` en Docker; vacío sin Docker | Enlaces de la tarjeta «Herramientas externas» de la página Base de datos (vacío la oculta) |
| `SOFT_DELETE_RETENTION` | `30d` | Días antes de la purga automática (TTL) |
| `JAVA_OPTS` | vacío | Opciones adicionales de la JVM |

> **Seguridad**: por defecto el panel y Mongo Express están abiertos para facilitar la evaluación local; cualquiera que alcance esos puertos puede modificar datos. Si se expone el stack fuera de la máquina, se debe activar `ADMIN_AUTH_ENABLED=true` y `MONGO_EXPRESS_BASICAUTH=true` y cambiar las credenciales. El despliegue de Terraform en AWS App Runner activa el login por defecto. La protección CSRF de los formularios del panel está siempre activa y la API es pública y no usa CSRF.

## Primeros pasos con curl

Los ejemplos usan el puerto 8080. Los identificadores se guardan en variables con `jq`; si no está disponible, se copian los `id` de cada respuesta.

**1. Crear una franquicia (ruta en español).** `es_name` es obligatorio; `en_name` es opcional.

```bash
API=http://localhost:8080/api/v1
FID=$(curl -s -X POST $API/es/franquicias -H 'Content-Type: application/json' \
  -d '{"es_name":"Hamburguesas El Corral","en_name":"El Corral Burgers"}' | jq -r .id)
echo $FID
```

**2. Agregar una sucursal.**

```bash
BID=$(curl -s -X POST $API/es/franquicias/$FID/sucursales -H 'Content-Type: application/json' \
  -d '{"es_name":"Sucursal Centro","en_name":"Downtown Branch"}' | jq -r .id)
```

**3. Agregar productos** (`stock` por defecto `0`).

```bash
PID=$(curl -s -X POST $API/es/franquicias/$FID/sucursales/$BID/productos -H 'Content-Type: application/json' \
  -d '{"es_name":"Hamburguesa Clásica","en_name":"Classic Burger","stock":100}' | jq -r .id)

curl -s -X POST $API/es/franquicias/$FID/sucursales/$BID/productos -H 'Content-Type: application/json' \
  -d '{"es_name":"Papas Fritas","stock":40}'
```

**4. Movimientos de stock (relativos y atómicos).** Éxito:

```bash
curl -s -X POST $API/es/franquicias/$FID/sucursales/$BID/productos/$PID/stock/movimientos \
  -H 'Content-Type: application/json' -d '{"delta":-80}'
```

El producto queda con `stock: 20`. Al solicitar más de lo disponible, la API responde con un **409**:

```bash
curl -s -X POST $API/es/franquicias/$FID/sucursales/$BID/productos/$PID/stock/movimientos \
  -H 'Content-Type: application/json' -d '{"delta":-50}'
```

```json
{
  "title": "Conflicto",
  "status": 409,
  "detail": "Stock insuficiente: solo quedan 20 unidades disponibles y se solicitaron 50.",
  "available": 20,
  "requested": 50,
  "instance": "/api/v1/es/franquicias/<FID>/sucursales/<BID>/productos/<PID>/stock/movimientos"
}
```

**5. `ETag` e `If-Match` (valor absoluto con control de versión).**

```bash
curl -si $API/es/franquicias/$FID/sucursales/$BID/productos/$PID | grep -i '^etag'
# ETag: "1"

# Coincide: 200 y la versión sube
curl -s -X PATCH $API/es/franquicias/$FID/sucursales/$BID/productos/$PID/stock \
  -H 'Content-Type: application/json' -H 'If-Match: "1"' -d '{"stock":60}'

# Versión desactualizada: 409 con currentStock y currentVersion
curl -s -X PATCH $API/es/franquicias/$FID/sucursales/$BID/productos/$PID/stock \
  -H 'Content-Type: application/json' -H 'If-Match: "1"' -d '{"stock":10}'
```

Sin `If-Match` el cambio es igualmente atómico, pero la última escritura gana.

**6. Producto con más stock por sucursal.**

```bash
curl -s $API/es/franquicias/$FID/productos-mayor-stock
```

**7. Renombrar** (cualquier entidad; aquí la franquicia).

```bash
curl -s -X PATCH $API/es/franquicias/$FID -H 'Content-Type: application/json' \
  -d '{"es_name":"Hamburguesas El Corral Colombia","en_name":"El Corral Burgers Colombia"}'
```

**8. Eliminar y restaurar.** Eliminar es lógico y en cascada; la papelera del panel muestra los días restantes.

```bash
curl -i -X DELETE $API/es/franquicias/$FID                       # 204
curl -s -o /dev/null -w '%{http_code}\n' $API/es/franquicias/$FID # 404
curl -s -X POST $API/es/franquicias/$FID/restaurar                # 200: vuelve con sus hijos
```

**9. Ruta en inglés y *fallback*.** Los mismos datos en `/en/...`; `name` se resuelve en inglés. Si `en_name` no existe, `name` devuelve el español (ahí está `Papas Fritas`, creada sin `en_name`).

```bash
curl -s $API/en/franchises/$FID/branches/$BID/products
curl -s -X POST $API/en/franchises/$FID/branches/$BID/products/$PID/stock/movements \
  -H 'Content-Type: application/json' -d '{"delta":-500}'      # 409 con el detalle en inglés
```

## Swagger UI

Se abre http://localhost:8080/swagger-ui.html. Arriba a la derecha hay un selector de definición con dos grupos:

- **es**: rutas `/api/v1/es/**` (franquicias, sucursales, productos, eventos).
- **en**: rutas `/api/v1/en/**`.

Cada operación documenta parámetros, ejemplos y valores por defecto (por ejemplo `stock` = `0`) y las respuestas de error 400, 404 y 409. Con **Try it out** → **Execute** se puede llamar a la API directamente. La especificación está en `/v3/api-docs`.

## Panel de administración

1. Se entra a http://localhost:8080/admin: el panel está **abierto** (sin login) y la cabecera muestra la insignia **Acceso abierto**. Con `ADMIN_AUTH_ENABLED=true` se pide inicio de sesión con `admin` / `admin12345` (o los valores de `ADMIN_USERNAME` y `ADMIN_PASSWORD`) y la cabecera muestra el usuario y **Salir**.
2. **Panel**: contadores de franquicias, sucursales y productos activos, elementos en papelera, traducciones faltantes y actividad reciente.
3. **Franquicias, sucursales y productos**: listado con búsqueda y paginación; crear, editar, ver detalle y eliminar. Antes de eliminar se muestra el impacto en cascada. En los productos se puede fijar el stock o aplicar un movimiento relativo.
4. **Papelera** (`/admin/trash`): elementos eliminados con su ubicación, la fecha de eliminación y los **días restantes** antes de la purga; permite restaurarlos.
5. **Bitácora** (`/admin/audit`): registro de cada creación, actualización, eliminación, restauración y movimiento de stock rechazado, con actor, entidad y cambios (antes/después); se puede filtrar por entidad y acción. Las acciones hechas desde el panel quedan atribuidas al usuario conectado, a `panel` si el acceso es abierto y a `api` las de la API.
6. **Traducciones** (`/admin/translations`): entidades activas sin nombre en inglés, con edición en línea y opción de ver solo las faltantes.
   **Base de datos** (`/admin/database`): conteos, índices, visor de documentos y estado de la caché Redis; ver [Monitoreo y datos](#monitoreo-y-datos).
7. El panel está disponible en español e inglés y muestra una insignia **En vivo** cuando la conexión de eventos está activa (cambia a **Desconectado** si se pierde).

## Tiempo real

Los cambios llegan a los clientes por Server-Sent Events. Demostración con dos terminales:

```bash
# Terminal 1: se escuchan todos los cambios (o /api/v1/es/eventos)
curl -N -H 'Accept: text/event-stream' http://localhost:8080/api/v1/en/events

# Solo una franquicia
curl -N -H 'Accept: text/event-stream' http://localhost:8080/api/v1/en/franchises/$FID/events
```

```bash
# Terminal 2: se cambia el stock
curl -s -X POST $API/es/franquicias/$FID/sucursales/$BID/productos/$PID/stock/movimientos \
  -H 'Content-Type: application/json' -d '{"delta":-1}'
```

En la terminal 1 aparece un evento como:

```text
id:7c9e6679-7425-40de-944b-e07fc1f90ae7
event:UPDATE
data:{"eventId":"7c9e6679-...","action":"UPDATE","entityType":"Product","entityId":"...","stock":19,"name":"Classic Burger","es_name":"Hamburguesa Clásica","en_name":"Classic Burger", ...}
```

Cada 15 segundos llega además un comentario `heartbeat` que mantiene viva la conexión. También se puede abrir el panel `/admin` en **dos pestañas** de la misma franquicia: al cambiar el stock en una, la otra se actualiza sin recargar y la insignia **En vivo** permanece activa.

## Monitoreo y datos

### Página «Base de datos» del panel

Lo más rápido es consultarlo desde el propio panel: http://localhost:8080/admin/database (menú lateral **Base de datos**; también hay una tarjeta en el **Panel** inicial). Es de solo lectura, excepto el botón de vaciar la caché.

- **MongoDB**: por cada colección (`franchises`, `branches`, `products`, `audit_logs`), documentos totales, activos y en papelera, tamaño de los datos y del almacenamiento (`n/d` si el servidor no entrega `collStats`) y sus índices con el TTL legible (por ejemplo `deletedAt_ttl` → `30 días`).
- **Visor de documentos** (clic en el nombre de una colección, `/admin/database/mongo/{coleccion}`): los últimos 20 documentos por `_id` descendente como JSON formateado, con filtro «Incluir eliminados / Solo activos / Solo eliminados» y búsqueda por `_id`. Solo se pueden ver esas cuatro colecciones.
- **Redis**: estado (si Redis no responde o la caché está desactivada, se muestra «Redis no disponible — sirviendo desde MongoDB» y la API sigue funcionando desde MongoDB), contadores de aciertos, fallos, tasa de aciertos y evicciones, y las claves `franchises:*` (recorridas con `SCAN`, nunca `KEYS`) con tipo, TTL restante y tamaño; un clic muestra el JSON cacheado.
- **Vaciar caché**: borra únicamente las claves `franchises:*`, muestra cuántas eliminó y deja una entrada `PURGE` de tipo `Cache` en la bitácora. Las lecturas siguientes se recargan desde MongoDB.
- **Herramientas externas**: tarjetas con enlaces a Mongo Express y RedisInsight. Los enlaces salen de `MONGO_EXPRESS_PUBLIC_URL` y `REDISINSIGHT_PUBLIC_URL` (con Docker ya apuntan a los puertos que eligió `start.sh`); si están vacías, la tarjeta se oculta.

Para ir más a fondo están Mongo Express y RedisInsight (interfaces web) y las herramientas de línea de comandos que siguen.

### MongoDB

**Mongo Express** (interfaz web): http://localhost:8081, abierto por defecto (con `MONGO_EXPRESS_BASICAUTH=true` pide `MONGO_EXPRESS_USER` / `MONGO_EXPRESS_PASSWORD`, por defecto `admin` / `admin12345`). Se elige la base `franchises` y se exploran las colecciones `franchises`, `branches`, `products` y `audit_logs`.

**mongosh** dentro del contenedor:

```bash
docker compose exec mongo mongosh franchises
```

Consultas útiles (los nombres se guardan como `es_name` / `en_name`):

```javascript
// Franquicias activas vs. eliminadas (borrado lógico)
db.franchises.find({ deletedAt: null })
db.franchises.find({ deletedAt: { $ne: null } })
db.products.countDocuments({ deletedAt: null })
db.products.countDocuments({ deletedAt: { $ne: null } })

// Días que faltan para la purga automática (retención por defecto: 30 días)
db.products.aggregate([
  { $match: { deletedAt: { $ne: null } } },
  { $project: {
      es_name: 1,
      deletedAt: 1,
      purgeAt: { $dateAdd: { startDate: "$deletedAt", unit: "day", amount: 30 } },
      daysLeft: { $dateDiff: {
        startDate: "$$NOW",
        endDate: { $dateAdd: { startDate: "$deletedAt", unit: "day", amount: 30 } },
        unit: "day" } } } }
])

// Últimos 10 movimientos de la bitácora
db.audit_logs.find().sort({ timestamp: -1 }).limit(10)
db.audit_logs.find({ action: "STOCK_REJECTED" }).sort({ timestamp: -1 }).limit(5)

// Índices: el TTL aparece como expireAfterSeconds (30 días = 2592000)
db.products.getIndexes()
```

En `db.products.getIndexes()` aparece el índice `deletedAt_ttl` con `expireAfterSeconds: 2592000`. Si se cambia `SOFT_DELETE_RETENTION`, el valor se actualiza al reiniciar la aplicación; en ese caso también se ajusta el `30` de la agregación.

**MongoDB Compass** (aplicación de escritorio): la conexión se realiza con `mongodb://localhost:27017/franchises` (o el `MONGO_PORT` que haya impreso el script).

### Redis

Redis solo se usa como caché y como canal de eventos; MongoDB es la fuente de verdad.

**RedisInsight**: http://localhost:5540. En el primer arranque pide aceptar los términos de uso (EULA), tras lo cual se puede continuar. La base `franchises-redis` se registra sola; si no aparece, se agrega manualmente con host `redis` y puerto `6379` (dentro de la red de Docker, no `localhost`).

**redis-cli** dentro del contenedor:

```bash
docker compose exec redis redis-cli
```

```text
KEYS franchises:*                       # franchises:detail:<id> y franchises:top-stock:<id>
TTL franchises:detail:<franchiseId>     # segundos restantes (10 min por defecto)
GET franchises:detail:<franchiseId>     # JSON cacheado
MONITOR                                 # comandos en vivo (Ctrl+C para salir)
SUBSCRIBE franchises:events             # eventos de cambio en tiempo real
INFO stats                              # keyspace_hits y keyspace_misses
```

Para ver los eventos en vivo, se mantiene `SUBSCRIBE franchises:events` en una terminal y se modifica el stock desde otra.

### Métricas de la aplicación

```bash
curl -s http://localhost:8080/actuator/health
curl -s 'http://localhost:8080/actuator/metrics/franchises.cache.requests?tag=result:hit'
curl -s 'http://localhost:8080/actuator/metrics/franchises.cache.requests?tag=result:miss'
curl -s http://localhost:8080/actuator/metrics/franchises.cache.evictions
```

Las métricas de peticiones se pueden filtrar también por `cache:detail` o `cache:top-stock`. Si Redis no está disponible, `/actuator/health` **permanece `UP`**: Redis aparece como detalle con modo `fallback-mongodb`, las lecturas se sirven desde MongoDB y la aplicación evita Redis durante `app.cache.retry-after` (30 s por defecto) antes de reintentar.

### Cómo ver el comportamiento de la caché, paso a paso

1. Se obtiene un `FID` (ver [primeros pasos](#primeros-pasos-con-curl)) y se verifica que no hay claves: `docker compose exec redis redis-cli KEYS 'franchises:*'` → vacío.
2. Primera lectura: `curl -s $API/es/franquicias/$FID > /dev/null`. Es un **miss**: se lee de MongoDB y se guarda en Redis. `KEYS franchises:*` ahora muestra `franchises:detail:<FID>`, y `TTL` cuenta hacia atrás desde 600.
3. Segunda lectura (mismo comando): es un **hit**. Se comprueba `.../metrics/franchises.cache.requests?tag=result:hit` (sube en 1) y `INFO stats` (`keyspace_hits`).
4. Se repite con `.../productos-mayor-stock` para ver `franchises:top-stock:<FID>`.
5. Se modifica algo, por ejemplo `PATCH` al nombre o un movimiento de stock: se produce una **evicción** (`franchises.cache.evictions` sube) y las claves de esa franquicia **desaparecen** (`KEYS franchises:*`).
6. La siguiente lectura vuelve a ser un miss y recarga la clave desde MongoDB.

### Por qué MongoDB y no MySQL ni DynamoDB

- Los datos son jerárquicos (franquicia → sucursal → producto) y encajan de forma natural en documentos, sin migraciones de esquema.
- `findAndModify` permite aplicar el movimiento de stock de forma **atómica** sobre un documento, con la condición `stock >= cantidad` incluida.
- Los **índices TTL** purgan el borrado lógico sin tareas programadas.
- MongoDB Atlas tiene un nivel gratuito (M0) que se aprovisiona con Terraform.
- MySQL implicaría un modelo relacional y migraciones sin una ventaja clara para este dominio; DynamoDB complicaría las consultas agregadas (top de stock) y el TTL flexible por colección.

## Ejecución sin Docker

Se requieren JDK 21, un MongoDB y un Redis locales (por ejemplo, levantados solo ellos con Docker):

```bash
docker compose up -d mongo redis
./gradlew bootRun
```

Por defecto la aplicación usa `mongodb://localhost:27017/franchises` y Redis en `localhost:6379`. Variables disponibles (en `application.yml`):

| Variable | Por defecto |
|----------|-------------|
| `MONGODB_URI` | `mongodb://localhost:27017/franchises` |
| `REDIS_HOST` / `REDIS_PORT` | `localhost` / `6379` |
| `SERVER_PORT` | `8080` |
| `SOFT_DELETE_RETENTION` | `30d` |
| `CACHE_ENABLED` / `CACHE_TTL` | `true` / `10m` |
| `EVENTS_REDIS_ENABLED` | `true` |
| `ADMIN_AUTH_ENABLED` | `false` |
| `ADMIN_USERNAME` / `ADMIN_PASSWORD` | `admin` / `admin12345` |
| `MONGO_EXPRESS_PUBLIC_URL` / `REDISINSIGHT_PUBLIC_URL` | vacío (oculta la tarjeta de herramientas) |

Si no se dispone de Redis, la aplicación sigue funcionando: usa MongoDB para las lecturas (`CACHE_ENABLED=false` lo desactiva explícitamente) y publica los eventos solo en la propia instancia (`EVENTS_REDIS_ENABLED=false`).

## Pruebas

```bash
./gradlew test
```

Las pruebas de integración levantan MongoDB y Redis con **Testcontainers**, así que necesitan Docker en ejecución; sin Docker se omiten y solo corren las unitarias y de capa web. El informe queda en `build/reports/tests/test/index.html`.

## Solución de problemas

| Síntoma | Causa y solución |
|---------|------------------|
| `El daemon de Docker no responde` | Abrir Docker Desktop o iniciar el servicio (`sudo systemctl start docker`) |
| Un puerto está ocupado | El script elige el siguiente libre y lo avisa; conviene revisar las URLs impresas. Para fijar uno, se define en `.env` |
| `Falta Docker Compose v2` | Actualizar Docker Desktop o instalar el plugin `docker-compose-plugin` |
| La construcción falla por límite de descargas (*rate limit*) de Docker Hub | Iniciar sesión con `docker login` y reintentar |
| Apple Silicon (arm64) | Las imágenes `mongo`, `redis` y `eclipse-temurin` tienen versión arm64 y funcionan sin cambios. Solo al construir para AWS App Runner se necesita `--platform linux/amd64` (ya incluido en `infra/deploy-aws.sh`) |
| `/actuator/health` responde **503** | MongoDB no está disponible o no responde. Se revisan `docker compose ps` y `docker compose logs mongo`. Si solo Redis falla, el estado sigue siendo `UP` |
| La aplicación no está lista tras 240 s | Se revisan los logs que imprime el script o `docker compose logs app`; en máquinas lentas se aumenta `HEALTH_TIMEOUT` |
| RedisInsight muestra la pantalla de términos | Es normal la primera vez: se acepta la EULA en el navegador |
| RedisInsight no muestra la base | Se agrega con host `redis`, puerto `6379` |
| `ADMIN_PASSWORD` cambiada pero el panel rechaza la clave | Solo aplica con `ADMIN_AUTH_ENABLED=true`. Se reinicia con `./stop.sh && ./start.sh`; las variables se leen al arrancar el contenedor |
| Se desea empezar de cero | `./stop.sh --purge` y luego `./start.sh` |

## Despliegue en la nube

La infraestructura está definida con Terraform en [`infra/terraform`](infra/terraform): un clúster **MongoDB Atlas M0** (gratuito) y un servicio **AWS App Runner** con imagen en ECR. El script `infra/deploy-aws.sh` encadena los pasos (Atlas, ECR, imagen `linux/amd64` y App Runner). Requiere credenciales propias de Atlas y AWS; el despliegue no está automatizado por CI/CD. Costos, prerrequisitos, variables y cómo destruir los recursos están en [infra/terraform/README.md](infra/terraform/README.md).
