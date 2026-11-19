# Intranet Futuro — SIGA

Base local de desarrollo del intranet preuniversitario: Angular 22 + PrimeNG 22, Spring Boot 4.1.2 con Java 21, PostgreSQL 18.7 y pgAdmin 9.19.

## Requisitos

- Docker Desktop con motor Linux e integración WSL habilitada.
- Ejecutar los comandos desde `/home/master/Intranet Futuro` en Ubuntu.

## Primer arranque

```bash
cp .env.example .env
# Cambiar POSTGRES_PASSWORD y PGADMIN_PASSWORD por valores propios
docker compose --profile admin up --build -d
docker compose --profile admin ps
```

La configuración local actual ya tiene un `.env` con contraseñas generadas. Ese archivo está excluido de Git.

| Servicio | Dirección |
|---|---|
| Angular | http://localhost:4200 |
| API / salud | http://localhost:8080/actuator/health |
| pgAdmin | http://localhost:5050 |
| PostgreSQL | localhost:5432 |

Para entrar a pgAdmin, use `PGADMIN_EMAIL` y `PGADMIN_PASSWORD` de `.env`. Para registrar la base, use host `postgres`, puerto `5432`, base `POSTGRES_DB`, usuario `POSTGRES_USER` y contraseña `POSTGRES_PASSWORD`.

## Comandos

```bash
docker compose --profile admin logs -f
docker compose --profile admin down
docker compose --profile admin up --build -d
```

`down` conserva los volúmenes de PostgreSQL y pgAdmin. Evite `down -v` si necesita conservar los datos locales.

El frontend sirve el proyecto Angular en modo desarrollo y enruta `/api` hacia Spring Boot. El backend se ejecuta desde un JAR construido en la imagen. Tras cambios de código del backend, reconstruya la imagen con `docker compose up --build -d`.

El backend ya incluye inicio de sesión JWT y lectura/creación de sedes. La cuenta inicial usa las variables `BOOTSTRAP_ADMIN_EMAIL` y `BOOTSTRAP_ADMIN_PASSWORD` de `.env`. Véase `docs/backend-primera-entrega.md` para rutas y alcance; los demás módulos siguen la especificación de `docs/`.