# Propuesta de plan y código: contenedores SIGA

**Estado:** entorno local implementado y levantado. El código de esta propuesta puede diferir de los archivos activos; consultar `compose.yaml` y los Dockerfiles.
**Fecha:** 18 de noviembre de 2026 · **Rama:** `bazan`

## Objetivo

Entorno local de desarrollo con Angular, Spring Boot + Java 21, PostgreSQL y pgAdmin, coordinados con Docker Compose. Nginx, HTTPS, VPS y backups quedan para producción, como indica la especificación.

## Plan tras el visto bueno

1. Generar el esqueleto mínimo de Spring Boot y Angular en `backend/` y `frontend/`.
2. Añadir Dockerfiles, `compose.yaml`, `.env.example` y exclusiones de `.gitignore`.
3. Configurar PostgreSQL con volumen persistente y healthcheck; Spring Boot esperará a que la base esté lista.
4. Habilitar pgAdmin mediante el perfil opcional `admin`.
5. Revisar configuración Compose y estado de salud. No se importará el respaldo MariaDB ni se correrán pruebas funcionales en esta fase.

## Versiones propuestas

| Componente | Propuesta | Razón |
|---|---|---|
| Java | 21 LTS | Según la especificación. |
| Spring Boot | 4.1.x | Línea con mantenimiento vigente y compatible con Java 21. |
| Angular | 22.x | Versión estable con soporte hasta junio de 2028. |
| Node.js | 24.15 o superior de la línea 24 LTS | Compatible con Angular 22. |
| PrimeNG | 22.x | Versión estable alineada con Angular 22. |
| PostgreSQL | 18.7 | Soportada; PG19 aún figura como release candidate al 18-11-2026. |
| pgAdmin | 9.19 | Etiqueta estable disponible al preparar esta propuesta. |

Decisión actual: Angular 22 y PrimeNG 22 sustituyen a Angular 20 y PrimeNG sin versión fijada del borrador inicial.

## Código propuesto

### `compose.yaml`

```yaml
services:
  postgres:
    image: postgres:18.7
    restart: unless-stopped
    environment:
      POSTGRES_DB: ${POSTGRES_DB:-siga}
      POSTGRES_USER: ${POSTGRES_USER:-siga_app}
      POSTGRES_PASSWORD: "${POSTGRES_PASSWORD:?Define POSTGRES_PASSWORD en .env}"
    ports:
      - "127.0.0.1:${POSTGRES_PORT:-5432}:5432"
    volumes:
      - postgres_data:/var/lib/postgresql
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U \"$${POSTGRES_USER}\" -d \"$${POSTGRES_DB}\""]
      interval: 5s
      timeout: 5s
      retries: 12
    networks: [siga]

  api:
    build:
      context: ./backend
      dockerfile: Dockerfile
    restart: unless-stopped
    environment:
      SPRING_DATASOURCE_URL: jdbc:postgresql://postgres:5432/${POSTGRES_DB:-siga}
      SPRING_DATASOURCE_USERNAME: ${POSTGRES_USER:-siga_app}
      SPRING_DATASOURCE_PASSWORD: "${POSTGRES_PASSWORD:?Define POSTGRES_PASSWORD en .env}"
      SERVER_PORT: 8080
    ports:
      - "127.0.0.1:${API_PORT:-8080}:8080"
    depends_on:
      postgres:
        condition: service_healthy
    networks: [siga]

  frontend:
    build:
      context: ./frontend
      dockerfile: Dockerfile
    restart: unless-stopped
    ports:
      - "127.0.0.1:${FRONTEND_PORT:-4200}:4200"
    depends_on: [api]
    networks: [siga]

  pgadmin:
    image: dpage/pgadmin4:9.19
    profiles: [admin]
    restart: unless-stopped
    environment:
      PGADMIN_DEFAULT_EMAIL: ${PGADMIN_EMAIL:?Define PGADMIN_EMAIL en .env}
      PGADMIN_DEFAULT_PASSWORD: "${PGADMIN_PASSWORD:?Define PGADMIN_PASSWORD en .env}"
    ports:
      - "127.0.0.1:${PGADMIN_PORT:-5050}:80"
    volumes:
      - pgadmin_data:/var/lib/pgadmin
    depends_on:
      postgres:
        condition: service_healthy
    networks: [siga]

networks:
  siga:
    driver: bridge

volumes:
  postgres_data:
  pgadmin_data:
```

### `backend/Dockerfile` — desarrollo

```dockerfile
FROM maven:3.9-eclipse-temurin-21
WORKDIR /workspace
COPY pom.xml ./
RUN mvn -B dependency:go-offline
COPY src ./src
EXPOSE 8080
CMD ["mvn", "spring-boot:run"]
```

El `pom.xml` incluirá Spring Web, Spring Data JPA, driver PostgreSQL y Flyway. Flyway gestionará el esquema nuevo; el respaldo legado no se importará automáticamente.

### `frontend/Dockerfile` — desarrollo

```dockerfile
FROM node:24-alpine
WORKDIR /workspace
COPY package*.json ./
RUN npm ci
COPY . .
EXPOSE 4200
CMD ["npm", "start", "--", "--host", "0.0.0.0", "--poll", "1000"]
```

### `.env.example`

```dotenv
POSTGRES_DB=siga
POSTGRES_USER=siga_app
POSTGRES_PASSWORD=CAMBIAR_POR_UN_SECRETO_LOCAL
POSTGRES_PORT=5432
API_PORT=8080
FRONTEND_PORT=4200
PGADMIN_EMAIL=admin@example.local
PGADMIN_PASSWORD=CAMBIAR_POR_UN_SECRETO_LOCAL
PGADMIN_PORT=5050
```

Se copiará como `.env` local y se excluirá de Git; solo se versionará el ejemplo, sin credenciales reales.

## Arranque previsto

```bash
cp .env.example .env
# Cambiar ambas contraseñas en .env
docker compose --profile admin up --build
```

Angular: http://localhost:4200 · API: http://localhost:8080 · pgAdmin: http://localhost:5050.
En pgAdmin, registrar el servidor con host `postgres` y puerto `5432`. PostgreSQL solo publica en `127.0.0.1`; contenedores se comunican por la red Compose.

## Autenticación acordada

Se usará Spring Security con JWT para la API. Se añadirá el starter OAuth2 Resource Server para validar JWT y el soporte JOSE de Spring Security para firma y verificación. El diseño contemplará tokens de acceso breves, renovación revocable con rotación y autorización vigente por rol, sede y recurso. Angular enviará el acceso con un interceptor HTTP y gestionará la renovación sin guardar tokens en localStorage. Las claves y credenciales quedarán fuera de Git.

## Aprobaciones a confirmar

- [x] Angular 22 y PrimeNG 22 seleccionados.
- [ ] PostgreSQL 18.7 y pgAdmin 9.19.
- [ ] pgAdmin opcional bajo el perfil `admin`.
- [ ] Puertos locales 4200, 8080, 5432 y 5050.
- [ ] Crear esqueletos mínimos frontend/backend, sin migrar datos todavía.

## Fuentes oficiales

- [Requisitos de Spring Boot 3.5](https://docs.spring.io/spring-boot/3.5/system-requirements.html)
- [Compatibilidad Angular](https://angular.dev/reference/versions) · [ciclo de soporte](https://angular.dev/reference/releases)
- [Versiones de PostgreSQL](https://www.postgresql.org/support/versioning/) · [PostgreSQL 19 RC](https://www.postgresql.org/about/news/postgresql-187-1712-1616-1520-1425-and-19-rc-2-released-3442/)
- [Etiquetas pgAdmin](https://hub.docker.com/r/dpage/pgadmin4/tags/) · [contenedor pgAdmin](https://www.pgadmin.org/docs/pgadmin4/latest/container_deployment.html)
