# Backend — segunda entrega: sesiones renovables

El inicio de sesión devuelve un JWT de acceso de 15 minutos y establece una cookie `siga_refresh` de 7 días. La cookie es `HttpOnly`, `SameSite=Strict` y limitada a `/api/auth`. El backend guarda únicamente el hash SHA-256 del token de renovación.

| Método | Ruta | Resultado |
|---|---|---|
| POST | `/api/auth/login` | Devuelve el JWT y crea la cookie de renovación. |
| POST | `/api/auth/refresh` | Invalida el token anterior, emite otro JWT y rota la cookie. |
| POST | `/api/auth/logout` | Revoca el token de renovación y borra la cookie. |

`refresh` y `logout` exigen un encabezado `Origin` que coincida exactamente con `FRONTEND_ORIGIN`. El frontend debe enviar credenciales de navegador en estas solicitudes. `REFRESH_COOKIE_SECURE=false` permite desarrollo HTTP local; en producción se debe configurar `true` y servir por HTTPS. La migración Flyway V2 crea la tabla de sesiones y V3 ajusta el tipo del hash para la validación del esquema.

El cierre de sesión impide renovar la sesión. Un JWT de acceso ya emitido sigue válido hasta su vencimiento, como máximo 15 minutos. La asignación y el filtrado de sedes se desarrollaron en la tercera entrega; la autorización por recurso sigue pendiente.

## Comprobación manual

Con los contenedores levantados, se verificaron los códigos HTTP: `login` 200, `refresh` 200, reutilización del token anterior 401, `logout` 204 y renovación posterior al cierre 401.
