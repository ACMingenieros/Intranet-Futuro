# Reglas de la intranet (versión del 28/11/2026)

Este documento manda sobre las entregas anteriores de `docs/`, que describen la versión previa (sedes, turnos, portales, comunicados).

## Roles

| Rol | Puede |
|---|---|
| Superadministrador | Todo, salvo abrir el panel de marcado: usuarios, aulas, ciclos, configuración, exportar todo. |
| Director | Crear, editar y cerrar mataderos; ver claves y notas; aprobar justificaciones; consultar alumnos, asistencia, pagos, reportes y registro de actividad. |
| Secretaría | Alumnos, apoderados, cobros, justificaciones (registrar), reportes. |
| Auxiliar | Panel de marcado, corregir asistencia y registrar respuestas de mataderos abiertos, solo de sus aulas. |

Son ejemplos: cada rol lo crea el superadministrador en «Roles y permisos». El catálogo exacto de permisos está en `backend/src/main/java/pe/academiafuturo/siga/security/Permiso.java`.

## Fotos

- Foto del alumno: JPG o PNG de hasta 2 MB. Se guarda en la carpeta `/datos/fotos` del servidor (volumen `siga_fotos`), reducida a 480 px y sin metadatos.
- Se muestra en el panel de marcado solo si el alumno es de un aula abierta, para verificar la identidad.
- Al respaldar, copia también las fotos (volumen `siga_fotos`). Un respaldo de la base sin las fotos no restaura el sistema completo.

## Asistencia

- Solo un auxiliar abre el panel. Mientras está abierto, esa sesión no puede hacer nada más; se cierra con su contraseña.
- Puntual hasta la hora de entrada del aula más la tolerancia; después, tardanza. Manda el reloj del servidor.
- Falta: alumno sin marca en un día pasado en que su aula sí tuvo al menos una marca. Al reactivar a un alumno, el conteo empieza de nuevo.
- Las correcciones piden motivo y quedan en el registro de actividad.
- El panel no verifica identidad: alguien puede escribir el DNI de un compañero ausente. El auxiliar debe supervisar y contrastar el conteo.

## Mataderos

- De 1 a 50 preguntas; cada una con curso, clave (A a E), puntos y resta por error.
- Nota = puntos de las correctas menos resta de las erradas. En blanco vale 0. Puede ser negativa.
- Se guardan las alternativas marcadas, nunca puntajes escritos a mano.
- El auxiliar no ve la clave; ve las notas recién cuando el matadero está cerrado. Cerrado, solo lo editan director o superadministrador.
- Con respuestas registradas no cambia la cantidad de preguntas. Corregir clave o puntos recalcula las notas y queda registrado.

### Importación

Primera columna: DNI o nombre completo. Luego una columna por pregunta (P1, P2, ...) con A, B, C, D, E o vacío.
Se puede subir `.xlsx` o `.csv`, o pegar las celdas. Antes de guardar se muestra una revisión editable.

## Pagos

- Monto y día generales, con excepción por alumno. Monto 0: no se generan cuotas.
- Las cuotas se generan desde la fecha de inicio de cobro hasta hoy más los días de aviso (como máximo dos años atrás).
- Cambiar el monto no modifica cuotas ya creadas. Los pagos no se borran: se anulan con motivo.

## Registro de actividad

Guarda quién, cuándo, qué y el antes y después. La base de datos rechaza editar o borrar filas.
Esto protege contra usuarios del sistema, no contra quien administre la base de datos o la PC.

## Decisiones técnicas

- Acceso a datos con `JdbcClient` y SQL (reemplaza a JPA descrito en `arquitectura-backend.md`).
- Migraciones Flyway; `V8__intranet_academia.sql` agrega el modelo nuevo sin borrar tablas antiguas, que quedan sin uso.
- Token de acceso en memoria (JWT HS256) y cookie de renovación HttpOnly, SameSite=Strict, con rotación.
- El bloqueo por intentos fallidos se guarda en memoria: se reinicia al reiniciar el servidor.
