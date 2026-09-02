# Auth Service

Microservicio de identidad construido con **Spring Boot + PostgreSQL**, el proveedor de identidad de un sistema de microservicios políglota. Gestiona el registro/login de usuarios y emite JWT; un servicio separado en **NestJS** (`chat`) verifica esos JWT de forma local y le pregunta a este servicio, por NATS, si un conjunto de IDs de usuario realmente existen — sin código compartido, sin framework compartido, solo un contrato JSON plano entre dos runtimes distintos.

> Parte de un proyecto más grande: un servicio `chat` (Node.js/NestJS) consume los JWT que este servicio emite y se comunica con él por NATS. Ver los enlaces al final de este README.

## Por qué este proyecto

Este servicio existe para demostrar interoperabilidad real entre dos ecosistemas, no solo para tener un endpoint de login. En concreto:

- **Java y Node.js intercambiando JWT**: este servicio firma tokens HS256 con `jjwt`; `chat` los verifica con `jsonwebtoken` — mismo secreto, mismo algoritmo, cero acoplamiento a los internals de ninguna de las dos librerías.
- **Java y Node.js hablando por NATS sin envoltorio de framework**: `chat` no usa `@nestjs/microservices` y este servicio no depende de las abstracciones de mensajería de Spring — ambos hablan directamente con el cliente NATS crudo (`jnats` aquí, `@nats-io/transport-node` del otro lado) y solo se ponen de acuerdo en payloads JSON planos sobre subjects con nombre. Fue una decisión deliberada: un envoltorio propio de cualquiera de los dos frameworks obligaría al otro lenguaje a hacer ingeniería inversa de ese formato.
- **El fork de Jackson en Spring Boot 4**: Spring Boot 4 trae un `ObjectMapper` autoconfigurado del nuevo paquete `tools.jackson` (Jackson 3), distinto del clásico `com.fasterxml.jackson` (2.x) que `jjwt-jackson` y la (de)serialización propia de NATS de este servicio esperan — se resolvió instanciando el `ObjectMapper` clásico directamente donde hace falta, en vez de depender de la inyección de dependencias de Spring para eso.

## Arquitectura

- Estructura en capas típica de Spring Boot (`auth` / `user` / `security` / `nats` / `config`) en lugar del esquema hexagonal usado en `chat` — cada servicio sigue el patrón idiomático de su propio ecosistema en vez de forzar una misma arquitectura sobre ambos stacks.
- **Autenticación HTTP sin estado**: `/api/auth/**` es público (registro y login), todo lo demás requiere un JWT válido; sin sesiones del lado del servidor (`SessionCreationPolicy.STATELESS`).
- **Hash de contraseñas** con BCrypt (Spring Security).
- **Listener de NATS** (`UsersNatsListener`) se suscribe a `users.findById` / `users.findByIds` al arrancar y responde con JSON plano, para que `chat` pueda validar los participantes de una conversación antes de crearla.

```
┌──────────────┐   POST /api/auth/register    ┌────────────────────┐
│   Cliente     │   POST /api/auth/login       │  auth (Java)         │
│               │ ─────────────────────────────▶  Spring Boot +       │
│               │◀──────────── JWT ─────────────  PostgreSQL          │
└──────────────┘                               └─────────┬──────────┘
                                                           │ NATS (crudo, JSON)
                                                users.findById(s)
                                                           │
                                                ┌──────────▼──────────┐
                                                │  chat (Node/NestJS)  │
                                                │  verifica el JWT     │
                                                │  localmente, sin ir  │
                                                │  y volver por HTTP   │
                                                └───────────────────────┘
```

## Funcionalidades

- Registro de usuarios (`name`, `email`, `password`), con restricción de email único a nivel de base de datos.
- Login que valida credenciales contra un hash BCrypt, devolviendo un JWT firmado si son correctas.
- Emisión de JWT con el shape que espera `chat` (HS256, secreto compartido, claims `{id, name}`).
- Endpoints de request/reply por NATS (`users.findById`, `users.findByIds`) para que otro servicio pueda verificar la existencia de un usuario sin exponer un endpoint HTTP interno para eso.
- Manejo centralizado de excepciones (`@RestControllerAdvice`) que devuelve cuerpos de error JSON consistentes para requests inválidos, credenciales incorrectas y fallos de validación.

## Stack tecnológico

| Capa | Tecnología |
|---|---|
| Framework | Spring Boot 4.1 (Java 21) |
| Persistencia | Spring Data JPA + PostgreSQL |
| Seguridad | Spring Security (BCrypt, filter chain sin estado) |
| JWT | jjwt (HS256) |
| Mensajería entre servicios | NATS (cliente Java crudo — `jnats`, sin wrapper de framework) |
| Build | Maven (vía Maven Wrapper, no requiere Maven instalado localmente) |

## Puesta en marcha

### Requisitos previos

- JDK 17+ (compilado y probado con JDK 21)
- Docker (para PostgreSQL y NATS)
- No hace falta Maven instalado — este repo incluye el Maven Wrapper (`mvnw` / `mvnw.cmd`)

### Variables de entorno

Spring no usa `.env`/dotenv de forma nativa — estas variables se exportan en el shell o en la configuración de ejecución del IDE. `application.yml` trae valores por defecto de desarrollo.

| Variable        | Default (dev)              | Descripción |
|-----------------|-----------------------------|--------------|
| `APP_PORT`      | `8001`                      | Puerto HTTP |
| `DB_HOST`       | `localhost`                 | Host de PostgreSQL |
| `DB_PORT`       | `5432`                      | Puerto de PostgreSQL |
| `DB_NAME`       | `authdb`                    | Nombre de la base de datos |
| `DB_USER`       | `postgres`                  | Usuario de la base de datos |
| `DB_PASSWORD`   | `postgres`                  | Password de la base de datos |
| `JWT_SECRET`    | `s3cr3t_compartido_chat_auth_microservicios_2025` | **Debe coincidir con el `JWT_SECRET` de `chat`.** Debe tener ≥32 caracteres — `jjwt` exige el mínimo de longitud de clave para HS256, a diferencia de `jsonwebtoken` en Node, que no lo valida. |
| `JWT_ALGORITHM` | `HS256`                     | Debe coincidir con `chat` |
| `NATS_URL`      | `nats://localhost:4222`     | Debe apuntar a la misma instancia de NATS que usa `chat` |

### Ejecutar

```bash
# infraestructura (PostgreSQL, NATS — desde el docker-compose.yml del proyecto raíz)
docker compose up -d

# servicio auth
./mvnw spring-boot:run       # Linux/Mac
mvnw.cmd spring-boot:run     # Windows
```

## API

### HTTP

| Método | Ruta | Body | Respuesta |
|---|---|---|---|
| `POST` | `/api/auth/register` | `{ "name", "email", "password" }` | `{ "token" }` |
| `POST` | `/api/auth/login` | `{ "email", "password" }` | `{ "token" }` |

### NATS (JSON plano, request/reply)

| Subject | Request | Respuesta |
|---|---|---|
| `users.findById` | `{ "id": 1 }` | `{ "id": 1, "name": "..." }` o `null` |
| `users.findByIds` | `[1, 2, 3]` | `[{ "id": 1, "name": "..." }, ...]` (los ids no encontrados se omiten) |

## Estructura del proyecto

```
src/main/java/com/chatapp/auth/
  AuthApplication.java
  auth/           # controller + DTOs de request/response (registro, login)
  user/           # entidad, repositorio, servicio
  security/       # firma/parseo de JWT
  nats/           # listener de NATS que responde users.findById(s)
  config/         # configuración de Spring Security, bean de conexión NATS
  exception/      # manejo centralizado de errores
```

## Repositorios relacionados

- `chat` — servicio de chat en tiempo real (Node.js/NestJS) que consume los JWT que este servicio emite y valida la existencia de participantes contra él por NATS.
- Proyecto raíz — configuración de Docker Compose que orquesta `auth`, `chat`, PostgreSQL, MongoDB, Redis y NATS en conjunto.

*(Actualizar estos enlaces con las URLs reales de los repos de GitHub una vez publicados.)*
