# Backend — primera entrega

La primera entrega funcional cubre autenticación de administrador mediante JWT y lectura/creación de sedes.

## API

| Método | Ruta | Acceso | Resultado |
|---|---|---|---|
| POST | `/api/auth/login` | Público | JWT de acceso, tipo Bearer y duración provisional de 900 segundos. |
| GET | `/api/sedes` | ADMIN | Lista de sedes. |
| POST | `/api/sedes` | ADMIN | Crea una sede con `codigo` y `nombre`. |
| GET | `/actuator/health` | Público | Estado de la API. |

El backend valida el JWT firmado y la base de datos aplica la unicidad del código de sede. Las solicitudes y respuestas usan DTO; las entidades JPA no se exponen directamente.

Flyway aplica `V1__identity_and_sedes.sql` al iniciar. La cuenta administrativa inicial se crea solo cuando la tabla `usuario` está vacía, usando `BOOTSTRAP_ADMIN_EMAIL` y `BOOTSTRAP_ADMIN_PASSWORD` de `.env`. El secreto de firma está en `JWT_SECRET`. Los valores reales no se versionan.

La renovación revocable y el cierre de sesión están descritos en `backend-segunda-entrega.md`. La asignación de usuarios a sedes, los permisos por sede y la auditoría siguen pendientes. Por ahora, la API admite un único rol administrativo y la lista de sedes queda restringida a ese rol.

## Comprobación manual

Con la API levantada, `GET /actuator/health` debe responder 200. `GET /api/sedes` sin token responde 401. Tras iniciar sesión, la misma consulta responde 200 con el encabezado `Authorization: Bearer <token>`.
