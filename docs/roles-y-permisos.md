# Roles y permisos

Un **permiso** es una llave para una puerta concreta del sistema. Un **rol** es un llavero: un nombre (por ejemplo «Secretaría») con las llaves que el superadministrador le pone. A cada persona se le da un llavero y, si hace falta, alguna llave suelta extra solo para ella.

## Cómo funciona

- En una instalación nueva solo existe el rol **Superadministrador**, que tiene todo y no se puede editar ni borrar. Los demás roles los crea él en **Administración → Roles y permisos**.
- A cada usuario del personal se le asigna un rol en **Usuarios**. Ahí también se le pueden dar **permisos adicionales** solo a esa persona.
- Los cambios surten efecto al instante: el servidor revisa los permisos en cada clic, no al iniciar sesión.
- Quien tiene el permiso de gestionar usuarios pero no es superadministrador solo puede asignar roles y permisos que él mismo ya tiene, y no puede tocar cuentas de superadministrador. Así nadie se fabrica más llaves de las que tiene.
- Un rol que alguien tiene asignado no se puede borrar: primero hay que cambiarles el rol.
- En instalaciones que ya existían, la actualización creó Director, Secretaría y Auxiliar con los mismos permisos de antes, solo si algún usuario los tenía.

## Catálogo de permisos

### Aulas y horarios
| Permiso | Qué permite |
|---|---|
| `AULAS_VER` | Ver aulas, ciclos y horarios (también abre la pantalla de inicio) |
| `AULAS_GESTIONAR` | Crear, editar y eliminar aulas y ciclos |
| `HORARIOS_GESTIONAR` | Crear, editar y eliminar horarios |
| `TODAS_LAS_AULAS` | Trabajar con todas las aulas. Sin él, la persona solo ve los alumnos, la asistencia y los mataderos de las aulas que se le asignen (como el auxiliar de antes) |

### Estudiantes
| Permiso | Qué permite |
|---|---|
| `ALUMNOS_VER` | Ver la lista y la ficha de los estudiantes |
| `ALUMNOS_GESTIONAR` | Registrar, editar e importar estudiantes, subir su foto y crear condiciones |
| `ALUMNOS_ELIMINAR` | Eliminar estudiantes sin historial (antes iba junto con gestionar) |
| `ALUMNOS_ACCESO` | Generar o restablecer la contraseña del portal del estudiante |
| `APODERADOS` | Ver y gestionar apoderados |

### Asistencia
| Permiso | Qué permite |
|---|---|
| `PANEL` | Abrir el panel de marcado de asistencia |
| `ASISTENCIA_VER` | Ver el registro de asistencia y las justificaciones |
| `ASISTENCIA_CORREGIR` | Corregir asistencia a mano, con motivo |
| `JUSTIFICACION_CREAR` | Registrar justificaciones |
| `JUSTIFICACION_RESOLVER` | Aprobar o rechazar justificaciones |

### Mataderos
| Permiso | Qué permite |
|---|---|
| `MATADERO_VER` | Ver mataderos y resultados (solo los cerrados, salvo que también los gestione) |
| `MATADERO_GESTIONAR` | Crear, editar, cerrar y eliminar mataderos y cursos; ver la clave de respuestas |
| `MATADERO_RESPUESTAS` | Registrar o importar las respuestas de los alumnos |

### Pagos
| Permiso | Qué permite |
|---|---|
| `PAGOS_VER` | Ver cuotas, pagos y deudores |
| `PAGOS_GESTIONAR` | Crear cuotas y registrar pagos |
| `PAGOS_ANULAR` | Anular o restaurar cuotas y anular recibos (antes iba junto con gestionar) |
| `PAGOS_CONFIGURAR` | Cambiar el monto y el día de pago de la mensualidad (antes iba junto con gestionar) |

### Reportes y sistema
| Permiso | Qué permite |
|---|---|
| `REPORTES` | Ver reportes y exportar la lista de estudiantes |
| `EXPORTAR_TODO` | Descargar todos los datos en un Excel |
| `USUARIOS` | Crear y editar usuarios del personal y ver los roles |
| `AJUSTES` | Cambiar la configuración y cargar o quitar los datos de ejemplo |
| `BITACORA` | Ver el registro de actividad |

### Solo del superadministrador (no se asignan)
- Crear, editar y eliminar roles.
- Crear o cambiar cuentas de superadministrador.

### Internos (no se asignan a mano)
- `PANEL_ACTIVO`: lo único que puede hacer una sesión mientras está en el panel de marcado.
- `PORTAL_ALUMNO`: lo único que puede hacer una cuenta de alumno.

## Portal del estudiante

- Al registrar o importar un estudiante se crea su cuenta. Su usuario **y su contraseña inicial** son su número de documento. No se le obliga a cambiarla: mientras siga siendo su documento, el portal le muestra un aviso para que la cambie, y la ficha del estudiante dice si ya la cambió. El personal nunca ve contraseñas.
- Riesgo conocido: un documento no es secreto. Quien conozca el DNI de un estudiante que no cambió su contraseña puede ver sus notas y su asistencia.
- Para estudiantes registrados antes de esta versión: botón **Accesos pendientes** en Estudiantes (solo crea las cuentas que falten). Si olvidó su contraseña: **Restablecer contraseña** en su ficha (vuelve a ser su documento y cierra sus sesiones abiertas).
- Las cuentas creadas antes con contraseña temporal que nunca se usó pasan solas a usar el documento al iniciar el servidor.
- Si se corrige el documento del estudiante, cambia su usuario; y su contraseña también, si seguía siendo el documento anterior.
- Junto al promedio y al puesto se muestra cuántos mataderos cerrados le tocaban y cuántos no rindió. Es solo un marcador: los no rendidos no cuentan como cero.
- Mismo enlace y mismo ingreso que el SIGA: el sistema reconoce el tipo de cuenta y muestra el portal. Una cuenta de alumno no puede usar nada del SIGA (el servidor responde «prohibido» a todo) y solo recibe sus propios datos.
- Ve: asistencia (con faltas, tardanzas y justificadas), mataderos cerrados con su nota, el promedio del grupo y su puesto, aciertos por curso, su promedio general (sobre 20) y su puesto general en el ciclo. No ve nombres ni notas de otros estudiantes.
- No ve mataderos abiertos: con pocas preguntas, la nota delataría la clave de respuestas.
