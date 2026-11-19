# Backend — sexta entrega: asistencia por QR o lista

La migración V7 incorpora `grupo`, `clase`, `clase_matricula`, `credencial_qr` y `asistencia`. Cada clase fija su padrón de matrículas activas al crearla y usa un solo método: `LISTA` o `QR`. La base impide dos asistencias para la misma matrícula y clase.

| Método | Ruta | Acceso | Función |
|---|---|---|---|
| POST | `/api/grupos` | ADMIN | Crea grupo para sede, período y ciclo. |
| PUT | `/api/matriculas/{id}/grupo/{id}` | ADMIN | Asigna una matrícula compatible a un grupo; no reemplaza una asignación previa. |
| GET | `/api/clases` | ADMIN o DOCENTE/OPERADOR | Lista clases de las sedes autorizadas. |
| POST | `/api/clases` | ADMIN o DOCENTE/OPERADOR de la sede | Crea clase con inicio, fin, tolerancia y método; fija el padrón. |
| GET | `/api/clases/{id}/lista` | Operador autorizado | Devuelve estudiantes y estados `PENDIENTE` o definitivos. |
| POST | `/api/clases/{id}/confirmar-lista` | Operador autorizado | Recibe `{"faltas":["<matriculaId>"]}`. Guarda `FALTA` para los marcados y `PRESENTE` para los demás. |
| POST | `/api/estudiantes/{id}/credencial-qr` | ADMIN | Emite un token opaco para el carné; revoca el anterior. El token se devuelve una sola vez. |
| POST | `/api/clases/{id}/escanear` | Operador autorizado | Recibe `{"token":"..."}`; valida credencial, clase, grupo, matrícula y horario. Guarda `PRESENTE` o `TARDE`. |
| POST | `/api/clases/{id}/cerrar-qr` | Operador autorizado | Tras el fin de la ventana, registra `FALTA` para quienes no se escanearon. |

En modo lista no se guarda ninguna asistencia antes de confirmar. Solo se aceptan identificadores del padrón de esa clase. En modo QR, los reescaneos se rechazan. El cierre y los escaneos bloquean la clase en la transacción para evitar cierres o registros simultáneos contradictorios. Se registra quién cerró la clase y quién creó cada asistencia.

Angular ya presenta inicio de sesión, selector de clases, padrón, casillas para marcar únicamente faltas, resumen previo a la confirmación y un campo para lectores QR que escriben el token como teclado. Aún faltan la lectura con cámara, la imagen imprimible del carné, la verificación visual con fotografía, la asignación de docentes a grupos/cursos, correcciones justificadas con auditoría y notificaciones. Por ahora, un docente u operador asignado a la sede puede operar cualquier grupo de esa sede. El cambio de grupo de una matrícula sigue pendiente de un flujo con historial.

## Comprobación manual

Con dos estudiantes y un docente temporales se verificó: padrón inicial pendiente, confirmación por lista con una falta y una presencia, rechazo de segunda confirmación, escaneo QR presente, rechazo de duplicado y cierre QR con la falta restante. Los datos temporales fueron retirados.
