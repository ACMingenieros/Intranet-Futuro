# Análisis de `localhost.sql`

## Resumen

El archivo `localhost.sql` es un respaldo de la base de datos MariaDB `admin_futuro`, generado por phpMyAdmin el 10 de octubre de 2026. Contiene **la estructura y datos** de ocho tablas. Incluye sentencias `CREATE TABLE`, `INSERT INTO`, índices de clave primaria y configuración de `AUTO_INCREMENT`.

## Tablas y campos

| Tabla | Propósito aparente | Campos |
|---|---|---|
| `alumno` | Datos de estudiantes y acceso | `alu_id`, `alu_codigo`, `alu_nombre`, `alu_apellido`, `alu_carrera`, `alu_modalidad`, `alu_veces`, `alu_direccion`, `alu_telefono`, `alu_cumple`, `alu_turno`, `alu_aula`, `alu_fecharegistro`, `alu_clave`, `alu_claveoriginal`, `alu_imagen`, `alu_email`, `alu_tipoprueba`, `alu_estado`, `estado` |
| `ciclo` | Ciclos académicos | `cic_id`, `cic_descripcion`, `cic_estado`, `estado` |
| `detalleexamen` | Resultados y respuestas de estudiantes | `de_id`, `alu_id`, `exa_id`, `tipo_prueba`, `buenas`, `malas`, `nocontestadas`, `puntaje`, `alternativas`, `de_estado`, `cic_id` |
| `examen` | Exámenes programados | `exa_id`, `cic_id`, `pun_id`, `exa_descripcion`, `exa_fecha`, `exa_cantidad`, `exa_alternativas`, `exa_estado`, `estado`, `exa_web`, `exa_comienzo`, `exa_final` |
| `matricula` | Inscripción de estudiantes en ciclos | `mat_id`, `mat_inicio`, `mat_final`, `cic_id`, `alu_id`, `mat_estado` |
| `puntaje` | Configuración de puntajes | `pun_id`, `pun_descripcion`, `pun_cantidad`, `pun_a`, `pun_b`, `pun_c`, `pun_d`, `pun_e`, `pun_estado`, `estado` |
| `tipousuario` | Tipos de usuario | `tu_id`, `tu_descripcion`, `tu_estado`, `estado` |
| `usuario` | Usuarios administrativos y acceso | `usu_id`, `usu_nombre`, `usu_apellido`, `usu_email`, `usu_clave`, `usu_claveoriginal`, `usu_imagen`, `usu_estado`, `estado`, `tu_id` |

## Relaciones deducidas

El respaldo **no declara claves foráneas**. Las siguientes relaciones se deducen de los nombres y tipos de columnas; la base de datos no las exige mediante restricciones `FOREIGN KEY`.

| Origen | Destino probable | Cardinalidad probable |
|---|---|---|
| `matricula.alu_id` | `alumno.alu_id` | Un alumno → muchas matrículas |
| `matricula.cic_id` | `ciclo.cic_id` | Un ciclo → muchas matrículas |
| `detalleexamen.alu_id` | `alumno.alu_id` | Un alumno → muchos resultados |
| `detalleexamen.exa_id` | `examen.exa_id` | Un examen → muchos resultados |
| `detalleexamen.cic_id` | `ciclo.cic_id` | Un ciclo → muchos resultados |
| `examen.cic_id` | `ciclo.cic_id` | Un ciclo → muchos exámenes |
| `examen.pun_id` | `puntaje.pun_id` | Una configuración → muchos exámenes |
| `usuario.tu_id` | `tipousuario.tu_id` | Un tipo → muchos usuarios |

```mermaid
erDiagram
    ALUMNO ||--o{ MATRICULA : alu_id
    CICLO ||--o{ MATRICULA : cic_id
    CICLO ||--o{ EXAMEN : cic_id
    PUNTAJE ||--o{ EXAMEN : pun_id
    ALUMNO ||--o{ DETALLEEXAMEN : alu_id
    EXAMEN ||--o{ DETALLEEXAMEN : exa_id
    CICLO ||--o{ DETALLEEXAMEN : cic_id
    TIPOUSUARIO ||--o{ USUARIO : tu_id
```

## Datos y seguridad

- Las ocho tablas contienen sentencias `INSERT INTO`; por tanto, el respaldo incluye registros además del diseño.
- `alumno` contiene nombres, direcciones, teléfonos y fechas de nacimiento.
- `alu_claveoriginal` y `usu_claveoriginal` son campos destinados a conservar contraseñas originales. En los registros revisados se observaron valores legibles en `alu_claveoriginal`, pese a existir hashes en `alu_clave`.
- Se recomienda restringir el acceso al respaldo, retirar el almacenamiento de contraseñas originales y cambiar las credenciales que sigan vigentes.

Este análisis se hizo mediante lectura del archivo. No se importó el respaldo ni se comprobó su integridad referencial o ejecución en MariaDB.
