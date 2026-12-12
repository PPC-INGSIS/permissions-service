# Permisos

Servicio de **Snippet Searcher** encargado de los accesos. Responde una sola pregunta: **¿qué puede hacer este usuario sobre este snippet?**

Auth0 sabe *quién es* el usuario, pero no sabe de quién es cada snippet ni con quién se compartió. Eso es dominio, y vive acá. Snippets consulta a este servicio antes de dejar ver, editar o compartir.

No conoce a los snippets más allá de su id: el nombre, el lenguaje y el contenido son de Snippets y del asset service.

## Qué guarda

Una sola tabla, `snippet_permission`, con la relación usuario ↔ snippet:

| Columna | Qué es |
|---|---|
| `snippet_id` | El snippet |
| `user_id` | El `sub` del token de Auth0. Un string opaco: acá no se interpreta, se compara |
| `role` | `OWNER` (creó el snippet) o `READ` (se lo compartieron) |

La clave primaria es **`(snippet_id, user_id)`**: un usuario tiene a lo sumo un rol por snippet. Además, un índice único parcial garantiza un solo `OWNER` por snippet.

## Stack

| | |
|---|---|
| Lenguaje | Kotlin 2.3 sobre Java 21 |
| Framework | Spring Boot 4.1 (Web MVC, Data JPA, Security, Actuator) |
| Base de datos | PostgreSQL 18 |
| Migraciones | Flyway |
| Build | Gradle (Kotlin DSL) |
| Calidad | ktlint, detekt, JaCoCo |
| Tests | JUnit 6 y Testcontainers |
| Observabilidad | Agente de Java de New Relic |

## Requisitos

- Java 21
- Docker (para la base y para los tests)
- Un token de GitHub con permiso `read:packages`: los plugins de build se bajan de GitHub Packages, que pide autenticación. Va en `~/.gradle/gradle.properties`, nunca en el repo:

```properties
gpr.user=<tu usuario de GitHub>
gpr.key=<tu token>
```

## Correrlo localmente

```bash
# 1. Crear el .env y completar las variables de Auth0 (ver Configuración)
cp .env.example .env
```

```bash
# 2. Levantar Postgres
docker compose up -d
```

```bash
# 3. Levantar el servicio
./gradlew bootRun
```

El servicio queda escuchando en `http://localhost:8080`. Se corta con `Ctrl+C`.

Para verificar que está funcionando y que llega a la base:

```bash
curl localhost:8080/actuator/health
# "status":"UP"   → todo bien
# "status":"DOWN" → el servicio corre, pero la base no responde
```

Para apagar la base: `docker compose down`. Los datos se conservan en el volumen `postgres-data`; para borrarlos también, `docker compose down -v`.

## Configuración

La base funciona sin configurar nada. **Las variables de Auth0 no tienen default**: si faltan, el servicio no arranca.

| Variable | Default | Qué es |
|---|---|---|
| `AUTH0_DOMAIN` | — | Dominio del tenant. Sin esto no arranca |
| `AUTH0_AUDIENCE` | — | Identifier de la API en Auth0. Sin esto no arranca |
| `DB_PORT` | `5434` | Puerto de la base en tu máquina |
| `POSTGRES_DB` | `permissions` | Nombre de la base |
| `POSTGRES_USER` | `permissions` | Usuario de la base |
| `POSTGRES_PASSWORD` | `permissions` | Contraseña de la base |
| `LOG_FORMAT` | `ecs` | Formato de los logs. Vacío los deja en texto plano |

Los valores de Auth0 son los mismos que los del `.env` de snippet-service.

El mismo `.env` lo leen **Docker Compose** (para crear la base) y **Spring** (para conectarse), así que los dos quedan siempre sincronizados.

- `.env` está en el `.gitignore`: es de cada máquina y **nunca** se sube.
- `.env.example` sí se sube: trae las dos obligatorias. El resto tiene default y se agrega solo para pisarlo.

La base solo acepta conexiones desde la propia máquina (`127.0.0.1`), no desde la red. Por eso las credenciales por defecto sirven únicamente para desarrollo local. En otros entornos se pasan por variables de entorno o secretos, nunca por el repo.

## Endpoints

### `POST /permissions`

Registra un acceso. Lo llama Snippets al crear un snippet (registra al dueño) y al compartirlo (registra a un lector).

```json
{ "snippetId": "...", "userId": "auth0|...", "role": "OWNER" }
```

| Respuesta | Cuándo |
|---|---|
| `201` | Se registró |
| `409` | Ese usuario ya tenía un rol sobre ese snippet |
| `400` | El rol no es `OWNER` ni `READ`, el `userId` está vacío o supera los 255 caracteres, o el cuerpo es inválido |
| `403` | El que pide no puede registrar ese acceso (ver [Autorización](#autorización)) |

### `GET /permissions/{snippetId}?userId=...`

El rol de ese usuario sobre ese snippet.

| Respuesta | Cuándo |
|---|---|
| `200` | `{ "snippetId": "...", "userId": "...", "role": "OWNER" }` |
| `400` | Falta el `userId`, o el `snippetId` no es un UUID |
| `404` | Ese usuario no tiene acceso |
| `403` | El `userId` no es el del token: solo se puede preguntar por uno mismo |

El `userId` va como **query param y no en el path**: es el `sub` de Auth0 y puede traer `/`, que Tomcat rechaza en el path aunque vaya codificado.

### `DELETE /permissions/{snippetId}`

Borra **todos** los accesos de un snippet, el del dueño y los compartidos. Lo llama Snippets al borrar un snippet.

| Respuesta | Cuándo |
|---|---|
| `204` | Se borraron, **y también si no había ninguno** |
| `400` | El `snippetId` no es un UUID |
| `403` | El snippet tiene otro dueño |

El pedido es idempotente: repetirlo da el mismo resultado.

### `GET /permissions?userId=...&role=...`

Los snippets a los que accede un usuario, con su rol. El `role` filtra y es opcional.

Sin accesos devuelve `200 []`, no `404`.

| Respuesta | Cuándo |
|---|---|
| `200` | La lista, vacía o no |
| `400` | Falta el `userId`, o el rol no es `OWNER` ni `READ` |
| `403` | El `userId` no es el del token: solo se pueden listar los propios |

## Autenticación

Todos los endpoints, salvo `/actuator/health`, exigen un token de Auth0. El scope que piden depende del método HTTP:

| Pedido | Scope que exige |
|---|---|
| `GET` | `read:snippets` |
| `POST`, `DELETE` | `write:snippets` |

Sin token responde `401`; con un token sin el scope, `403`. Snippets reenvía el token del usuario en cada llamada.

El token dice **quién llama**. Lo que ese usuario puede hacer se decide aparte, con la tabla: ver [Autorización](#autorización).

## Autorización

Cada operación se decide con el `sub` del token y con esta misma tabla: el dueño de un snippet es su fila con rol `OWNER`.

| Operación | Quién puede |
|---|---|
| `POST` con rol `OWNER` | Solo uno mismo (`userId` == `sub`), y solo si el snippet no tiene **otro** dueño |
| `POST` con rol `READ` | Solo el dueño del snippet |
| `DELETE /{snippetId}` | Solo el dueño. Un snippet sin dueño no se rechaza: no hay nada que borrar |
| `GET /{snippetId}?userId=` | Solo sobre uno mismo |
| `GET ?userId=` | Solo los propios |

- Si el dueño se registra otra vez recibe `409`, no `403`: repetir un pedido no es una falta de permisos.
- El `403` dice siempre lo mismo. Explicar el motivo revelaría si un snippet existe y de quién es.

Permisos solo reconoce usuarios. Los trabajos en segundo plano de Snippets no lo llaman, porque trabajan sobre los snippets propios de cada usuario. Un token de servicio (M2M) no es dueño de nada: recibiría `403` al registrar o borrar accesos de un snippet con dueño.

## Observabilidad

El servicio manda trazas, métricas y logs a New Relic con el **agente de Java**, según [infraestructura#46](https://github.com/PPC-INGSIS/infraestructura/issues/46).

- El jar del agente **no es una dependencia de la app**: el plugin `ppc.newrelic` lo baja y lo deja en `build/newrelic/` al correr `bootJar`. El Dockerfile lo copia a la imagen y arranca con `-javaagent:/app/newrelic.jar`.
- `newrelic/newrelic.yml` lleva **valores literales**: el agente **no entiende `${VAR}` en ese archivo**, lo deja como texto. Lo que cambia por entorno lo pisan las variables `NEW_RELIC_*`, que el agente lee solo. Por eso `app_name` dice `permissions-local` y en las VMs lo reemplaza `NEW_RELIC_APP_NAME`.
- En local queda apagado: `bootRun` no carga el agente y el compose de `infraestructura` manda `NEW_RELIC_AGENT_ENABLED=false` por defecto.

Los logs salen en **JSON (formato ECS)** a la salida estándar. `TraceContextFilter` pone el `trace.id` del agente en el MDC al entrar cada pedido, y el formato lo agrega a cada línea sin que nadie lo escriba. Es el mismo trace id que propaga el agente entre servicios, así que un log de Permisos se puede cruzar con la traza del pedido que lo originó.

Sin el agente, la API de New Relic devuelve vacío y no se agrega nada: la app corre igual en local y en los tests.

## Verificar

```bash
./gradlew check
```

Corre:

- **ktlint**: formato del código (espacios, saltos de línea, imports). Reglas en `.editorconfig`.
- **detekt**: estructura del código (complejidad, cantidad de returns, nombres). Reglas en `config/detekt/detekt.yml`.
- **Tests**, con un Postgres descartable levantado por Testcontainers (necesita Docker abierto).
- **Cobertura**: falla si queda por debajo del 80%. El reporte queda en `build/reports/jacoco/test/html/index.html`.

Si ktlint falla, la mayoría de los problemas se corrigen solos:

```bash
./gradlew ktlintFormat
```

## Git hooks

Se instalan solos la primera vez que corrés `./gradlew check`. Viven en `.githooks/` y se copian a `.git/hooks/`.

| Hook | Cuándo | Qué corre |
|---|---|---|
| `pre-commit` | Antes de cada commit | ktlint y detekt |
| `pre-push` | Antes de cada push | `./gradlew check` completo (necesita Docker abierto) |

## CI

Cada pull request a `dev` o `main` corre `./gradlew check` en GitHub Actions, con el workflow reusable compartido por todos los servicios del proyecto.

Al mergear a `dev` se construye la imagen, se publica en `ghcr.io` con el hash del commit como tag, y se actualiza `PERMISSIONS_TAG` en `versiones.env` de `infraestructura`, que dispara el deploy.

## Si desarrollás en Windows

`gradlew` tiene que quedar con LF: lo fuerza el `.gitattributes`. Con CRLF el shebang queda `#!/bin/sh\r`, que adentro de un contenedor Linux no existe, y `docker build` falla con `./gradlew: not found`.
