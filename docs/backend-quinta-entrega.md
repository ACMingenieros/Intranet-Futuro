# Backend — quinta entrega: personas, familias y matrículas

La migración V6 separa `usuario` de `persona` e incorpora `estudiante`, `apoderado`, `estudiante_apoderado`, `periodo_academico`, `ciclo` y `matricula`. Una persona puede existir sin cuenta. Una cuenta de estudiante o apoderado solo accede al portal después de vincularla a una persona del tipo correspondiente.

| Método | Ruta | Acceso | Resultado |
|---|---|---|---|
| POST | `/api/personas` | ADMIN | Crea persona y perfil `ESTUDIANTE` o `APODERADO`. |
| PUT | `/api/usuarios/{usuarioId}/persona/{personaId}` | ADMIN | Vincula una cuenta al perfil compatible. |
| POST | `/api/estudiantes/{id}/apoderados/{id}` | ADMIN | Vincula o reactiva un apoderado. |
| DELETE | `/api/estudiantes/{id}/apoderados/{id}` | ADMIN | Revoca el vínculo familiar. |
| POST | `/api/periodos` | ADMIN | Crea período académico. |
| POST | `/api/ciclos` | ADMIN | Crea ciclo. |
| POST | `/api/matriculas` | ADMIN | Crea matrícula activa para estudiante, período, ciclo y sede. |
| GET | `/api/mi/estudiantes` | ESTUDIANTE/APODERADO vinculado | Muestra el propio estudiante o los vinculados al apoderado. |
| GET | `/api/mi/matriculas` | ESTUDIANTE/APODERADO vinculado | Muestra únicamente matrículas de esos estudiantes. |

Las consultas `/api/mi/**` derivan el usuario del JWT y vuelven a comprobar su rol, estado y vínculo en la base de datos. Un apoderado sin vínculo activo no obtiene matrículas del estudiante. Se rechaza una segunda matrícula activa del mismo estudiante, período y ciclo; un índice parcial en PostgreSQL refuerza esa regla.

Esta es una matrícula mínima para establecer la autorización del portal. Aún faltan grupos y horarios, cambios históricos de sede y grupo, estados distintos de `ACTIVA`, importación Excel, datos personales adicionales y autorizaciones de notificación por apoderado. La creación y vinculación están restringidas a ADMIN en esta entrega; las operaciones de secretaría se habilitarán junto con permisos por recurso y sede.

## Comprobación manual

Se crearon personas, cuentas y matrícula temporales. El estudiante y su apoderado vinculado recibieron el identificador de esa matrícula desde `/api/mi/matriculas`; otro apoderado recibió una lista vacía. Los registros temporales se eliminaron después de la prueba.
