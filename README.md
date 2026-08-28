# auth

Microservicio de autenticación/usuarios (Spring Boot + Postgres), hermano de `../chat` (NestJS).
Contrato compartido con `chat`: mismo `JWT_SECRET`/`JWT_ALGORITHM` (HS256, verificado localmente en cada servicio) y comunicación NATS "cruda" (JSON plano, sin envelopes de framework).

## Variables de entorno

Spring no usa `.env`/dotenv nativamente — estas variables se exportan en el entorno antes de correr la app (o se configuran en la run configuration del IDE). `application.yml` trae defaults de desarrollo entre paréntesis.

| Variable        | Default (dev)              | Descripción                                   |
|-----------------|-----------------------------|------------------------------------------------|
| `APP_PORT`      | `8001`                      | Puerto HTTP del servicio                       |
| `DB_HOST`       | `localhost`                 | Host de Postgres                               |
| `DB_PORT`       | `5432`                      | Puerto de Postgres                             |
| `DB_NAME`       | `authdb`                    | Base de datos                                  |
| `DB_USER`       | `postgres`                  | Usuario de Postgres                            |
| `DB_PASSWORD`   | `postgres`                  | Password de Postgres                           |
| `JWT_SECRET`    | `s3cr3t_compartido_chat_auth_microservicios_2025` | **Debe ser el mismo valor que `chat/.env`**. Mínimo 32 caracteres: `jjwt` exige ≥256 bits para HS256 (a diferencia de `jsonwebtoken` en Node, que no lo valida) — con un secreto más corto, `auth` fallará al firmar el JWT. |
| `JWT_ALGORITHM` | `HS256`                     | Debe coincidir con `chat/.env`                 |
| `NATS_URL`      | `nats://localhost:4222`     | Debe apuntar al mismo NATS que usa `chat`      |

## Correr en desarrollo

Requiere JDK 17+ (probado con JDK 21). No hace falta Maven instalado — se usa el Maven Wrapper incluido.

```bash
# levantar infraestructura (nats, postgres, mongo, redis) desde app/docker-compose.yml
./mvnw spring-boot:run       # Linux/Mac
mvnw.cmd spring-boot:run     # Windows
```

## Endpoints HTTP

- `POST /api/auth/register` — `{ "name", "email", "password" }` → `{ "token" }`
- `POST /api/auth/login` — `{ "email", "password" }` → `{ "token" }`

## Contrato NATS (JSON plano, request-reply)

- `users.findById` — payload `{"id": 1}` → respuesta `{"id":1,"name":"..."}` o `null`
- `users.findByIds` — payload `[1,2,3]` → respuesta `[{"id":1,"name":"..."}, ...]` (ids no encontrados se omiten)
