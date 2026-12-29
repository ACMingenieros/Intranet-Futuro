# Conversado: no olvidar (intranet Futuro, SIGA)

Resumen de lo hablado con Claude sobre la intranet. Actualizado el **29-dic-2026**.
Si se borra el chat, se empieza leyendo este archivo.

> **Este repositorio es público.** Aquí nunca se escriben claves, datos del servidor, fallas sin corregir ni datos de estudiantes.

## 1. Lo que sigue

- [ ] Programar las clases de 2027 en **Calendario de clases**.
- [ ] Decidir si el repositorio pasa a privado.
- [ ] Elegir `main` como rama por defecto en GitHub: hoy se abre `bazan`, que tiene la versión anterior.
- [ ] Respaldo automático: el script anterior se retiró y falta un reemplazo probado.
- [ ] Manual en PDF: las figuras 19 a 21 tienen capturas antiguas.

## 2. Lo que ya está hecho

| Qué | Estado |
|---|---|
| Roles | Los crea el superadministrador; no vienen fijos |
| Portal del estudiante | Mismo enlace y mismo ingreso, solo lectura |
| Calendario de clases | Se cambia la fecha final, se quitan clases y se rechazan los cruces de horario |
| Avisos | La campana avisa si un aula no tiene clases o le quedan 7 días |
| Marcar asistencia | Muestra qué aulas tienen clase hoy |
| Pantallas en celular | 15 pantallas revisadas a 390 px, sin desbordes |
| Manual de usuario | `docs/Manual-de-usuario-SIGA-Futuro.pdf`, 61 páginas |

## 3. Ramas

- **`main`**: la principal. Último cambio: `15aabc0`, del 26-dic-2026.
- **`Marcos`**: donde se trabaja. Al 26-dic tenía el mismo contenido que `main`.
- **`bazan`**: la anterior, del 17-dic.

## 4. Para publicar una versión

El orden importa, porque las pantallas nuevas necesitan el servidor nuevo:

1. Respaldar la base de datos. La migración V17 no se deshace sola.
2. Actualizar el servidor.
3. Al final, subir las pantallas.

## 5. Decisiones y reglas

- **Privacidad:** el alumno ve solo su información. Del ranking, solo su puesto («7.° de 42»), nunca nombres ni notas de otros. Son menores de edad.
- En el portal solo aparecen los mataderos cerrados: con uno abierto, la nota revelaría la clave.
- No agregar ni quitar funciones sin pedirlo. Código limpio y ligero.
- Nunca `docker compose down -v` sin permiso: borra la base.
- Para probar, usar una copia aparte (`docker compose -p siga-qa`) con datos inventados.
- Commits a nombre de Marcos, en la rama `Marcos`, sin coautor. Preguntar antes de hacer commit y push.
- Mantener este archivo al día en cada conversación, sin esperar a que el usuario lo pida.
