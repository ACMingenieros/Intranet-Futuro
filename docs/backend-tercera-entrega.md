# Backend — tercera entrega: personal y sedes autorizadas

El administrador puede crear cuentas con los roles `ADMIN`, `COORDINADOR`, `SECRETARIA`, `DOCENTE`, `OPERADOR`, `TRABAJADOR`, `ESTUDIANTE` y `APODERADO`. Las cuentas requieren contraseña de al menos 12 caracteres; se guarda su hash BCrypt. La creación comprueba que el administrador siga activo en la base de datos.

Las asignaciones directas a sedes corresponden a `COORDINADOR`, `SECRETARIA`, `DOCENTE`, `OPERADOR` y `TRABAJADOR`. `ADMIN` tiene alcance global. La sede de estudiantes y apoderados se obtendrá de matrícula y vínculo familiar, respectivamente; esos modelos aún no existen. Crear su cuenta permite autenticarse, pero todavía no les da acceso a expedientes, notas o información familiar. La cuenta de acceso `usuario` permanece separada de `persona`, según el modelo conceptual.

| Método | Ruta | Acceso | Resultado |
|---|---|---|---|
| POST | `/api/usuarios` | ADMIN | Crea una cuenta administrativa, de personal, estudiante o apoderado. |
| POST | `/api/usuarios/{usuarioId}/sedes/{sedeId}` | ADMIN | Asigna una sede activa al usuario activo. |
| DELETE | `/api/usuarios/{usuarioId}/sedes/{sedeId}` | ADMIN | Revoca la asignación vigente. |
| GET | `/api/usuarios/{usuarioId}/sedes` | ADMIN | Muestra asignaciones vigentes y revocadas. |
| GET | `/api/sedes` | Autenticado | ADMIN ve todas; el personal ve solo sedes activas asignadas. |

La migración V4 crea `usuario_sede`. Cada asignación conserva fecha de alta y revocación; una nueva asignación tras revocar la anterior crea otra fila. La consulta de sedes se resuelve contra la base de datos en cada solicitud, de modo que una revocación afecta de inmediato a esa consulta sin esperar a que caduque el JWT.

La consulta individual de una sede y la identidad del administrador que asigna o revoca se añadieron en `backend-cuarta-entrega.md`. Cada endpoint futuro que use recursos de una sede deberá validar la asignación vigente en su `service`. Faltan los permisos detallados de los demás recursos.

## Comprobación manual

Se creó un docente temporal y una sede temporal. El docente veía 0 sedes antes de asignarlo, veía únicamente esa sede tras la asignación y volvió a ver 0 después de revocarla. La consulta administrativa de asignaciones con su JWT respondió 403. Se retiraron los datos temporales al terminar.
