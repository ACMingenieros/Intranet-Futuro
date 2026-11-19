# SIGA Preuniversitario — Especificación inicial del proyecto

**Versión:** 0.1 (borrador para validación)  
**Fecha:** 17 de noviembre de 2026  
**Estado:** Propuesta funcional y técnica; no constituye alcance contractual cerrado.

> **Registro de decisiones iniciales (18 de noviembre de 2026):** las definiciones acordadas durante el levantamiento se registran en la sección 14. Son criterios funcionales iniciales para el MVP y deben validarse con la operación de la academia antes de cerrar el diseño técnico. Las propuestas de este documento no se consideran automáticamente aprobadas.

## 1. Resumen ejecutivo

Desarrollar un **Sistema Integral de Gestión Académica Preuniversitaria Multisede (SIGA)** para una academia con **100 a 500 estudiantes inicialmente**, que centralice matrículas, estudiantes, apoderados, personal, asistencias mediante **carné QR**, notas, simulacros (denominados «mataderos» en el requerimiento original), comunicaciones y reportes.

La solución tendrá tres espacios: **intranet administrativa**, **portal de estudiantes y apoderados** y **punto de control de asistencia QR**. Se propone una aplicación web responsive, sin aplicación móvil nativa en el MVP.

### 1.1 Requisitos confirmados por el solicitante

- Tipo de institución: academia **preuniversitaria**.
- Volumen inicial: **100–500 estudiantes**.
- Operación: **varias sedes**.
- Asistencia: **carné con código QR** (sustituye la idea inicial de DNI digitado).
- Evaluaciones «mataderos»: **simulacros / exámenes**.
- Comunicación: avisos de asistencia, notas y **comunicados generales** a apoderados.
- Otros requerimientos originales: registro de notas, perfiles de estudiante/padre/trabajador y registro masivo.

### 1.2 Objetivo general

Centralizar la gestión académica y administrativa de la academia, reducir tareas manuales, ofrecer trazabilidad de asistencias y calificaciones, y mejorar la comunicación con las familias respetando permisos y privacidad.

## 2. Alcance y actores

### 2.1 Espacios del sistema

1. **Intranet administrativa:** dirección, coordinación, secretaría y docentes.
2. **Portal de estudiante y apoderado:** consultas académicas y comunicaciones.
3. **Punto de control QR:** escaneo supervisado en cada sede, mediante cámara o lector compatible.

### 2.2 Roles propuestos

| Rol | Responsabilidades principales |
|---|---|
| Administrador | Configuración global, sedes, permisos y auditoría |
| Director / coordinador | Supervisión académica, reportes y resultados |
| Secretaría | Matrículas, estudiantes, apoderados y justificaciones |
| Docente | Cursos asignados, evaluaciones y notas |
| Operador de asistencia | Escaneo QR y consulta limitada de identidad |
| Estudiante | Consulta de notas, asistencias, simulacros y avisos |
| Apoderado | Seguimiento de estudiantes vinculados y comunicados |
| Trabajador | Perfil y funciones según autorización |

**Principio de seguridad:** los permisos se validan en backend, por operación, recurso y sede; ocultar opciones en frontend no basta.

## 3. Módulos y submódulos definitivos

| N.º | Módulo | Submódulos |
|---|---|---|
| 1 | Organización institucional | Sedes, aulas, turnos, periodos, ciclos, grupos, horarios |
| 2 | Matrículas y estudiantes | Fichas, apoderados, matrículas, importación Excel, cambios de grupo, carnés |
| 3 | Personal y usuarios | Trabajadores, docentes, cuentas, roles, permisos y asignaciones |
| 4 | Asistencias QR | Credenciales, puntos de lectura, entradas, tardanzas, faltas, justificaciones y reportes |
| 5 | Gestión académica | Cursos, evaluaciones, notas, ponderaciones, promedios e historial |
| 6 | Simulacros | Programación, resultados, puntajes, rankings y evolución |
| 7 | Comunicaciones | Plantillas, avisos automáticos, comunicados, WhatsApp e historial de envíos |
| 8 | Portales de consulta | Portal estudiante, portal apoderado, perfiles, asistencia, notas y comunicados |
| 9 | Reportes e indicadores | Asistencia, rendimiento, simulacros, comparativas por sede y exportación |
| 10 | Configuración y auditoría | Parámetros, seguridad, bitácora, integraciones y respaldos |

## 4. Requisitos funcionales

### 4.1 Organización institucional

- **RF-001:** Registrar, editar y desactivar sedes.
- **RF-002:** Gestionar aulas, turnos y horarios por sede.
- **RF-003:** Crear periodos y ciclos académicos.
- **RF-004:** Crear grupos y asignarles estudiantes.
- **RF-005:** Asignar docentes a cursos y grupos.
- **RF-006:** Consultar información filtrada por sede y periodo.

### 4.2 Matrículas y estudiantes

- **RF-007:** Registrar estudiantes con DNI y datos personales.
- **RF-008:** Registrar uno o varios apoderados por estudiante.
- **RF-009:** Asociar un apoderado a varios estudiantes.
- **RF-010:** Matricular estudiantes en ciclo, sede y grupo.
- **RF-011:** Importar estudiantes y matrículas desde Excel.
- **RF-012:** Validar duplicados y datos incorrectos antes de importar.
- **RF-013:** Consultar el historial de matrículas.
- **RF-014:** Generar y descargar el carné QR del estudiante.

### 4.3 Personal y accesos

- **RF-015:** Registrar docentes y trabajadores administrativos.
- **RF-016:** Crear cuentas de acceso y asignar roles.
- **RF-017:** Restringir funciones según permisos y sedes asignadas.
- **RF-018:** Gestionar el estado de las cuentas.
- **RF-019:** Recuperar o restablecer credenciales.

### 4.4 Control de asistencia por QR o lista

- **RF-020:** Escanear carnés mediante cámara o lector QR.
- **RF-021:** Identificar la matrícula activa del estudiante.
- **RF-022:** Registrar asistencia por clase con fecha, hora, sede y punto de control.
- **RF-023:** Determinar si el estudiante llegó puntual o tarde.
- **RF-024:** Impedir registros duplicados para el mismo estudiante y clase.
- **RF-025:** Identificar faltas al finalizar la tolerancia configurada.
- **RF-026:** Permitir justificaciones y correcciones autorizadas.
- **RF-027:** Consultar y exportar reportes de asistencia.
- **RF-028:** Generar eventos de notificación para padres.
- **RF-028A:** Permitir al docente o auxiliar abrir la lista de estudiantes matriculados en una clase, marcar solo a quienes faltaron y confirmar el pase de lista. Al confirmar, los no marcados quedan presentes.
- **RF-028B:** Registrar el método utilizado (`QR` o `LISTA`) y quién confirmó la asistencia, sin generar registros ni avisos mientras el pase de lista siga pendiente.

### 4.5 Notas y rendimiento

- **RF-029:** Configurar cursos y evaluaciones.
- **RF-030:** Registrar notas individuales y masivas.
- **RF-031:** Calcular promedios según ponderaciones.
- **RF-032:** Publicar resultados para estudiantes y apoderados.
- **RF-033:** Consultar el historial de calificaciones.
- **RF-034:** Permitir correcciones autorizadas de notas.

### 4.6 Simulacros preuniversitarios

- **RF-035:** Programar simulacros por ciclo, sede o grupo.
- **RF-036:** Configurar áreas evaluadas y reglas de puntuación.
- **RF-037:** Registrar resultados individuales o importar puntajes masivamente.
- **RF-038:** Calcular puntajes totales y rankings.
- **RF-039:** Consultar evolución entre simulacros.
- **RF-040:** Publicar resultados a estudiantes y apoderados.

### 4.7 Comunicaciones

- **RF-041:** Registrar teléfonos y preferencias de comunicación.
- **RF-042:** Configurar plantillas de mensajes.
- **RF-043:** Notificar asistencias, tardanzas y faltas según reglas.
- **RF-044:** Enviar comunicados por sede, ciclo o grupo.
- **RF-045:** Registrar el estado de los mensajes enviados.
- **RF-046:** Reintentar envíos fallidos de forma controlada.
- **RF-047:** Consultar el historial de comunicaciones.

### 4.8 Portales de consulta

- **RF-048:** Permitir al estudiante consultar sus notas y asistencias.
- **RF-049:** Permitir al apoderado consultar los datos de sus hijos vinculados.
- **RF-050:** Mostrar resultados y rankings de simulacros autorizados.
- **RF-051:** Consultar horarios y comunicados institucionales.
- **RF-052:** Permitir solicitudes de justificación de faltas.

### 4.9 Reportes y seguridad

- **RF-053:** Mostrar indicadores generales y por sede.
- **RF-054:** Generar reportes de asistencia y rendimiento.
- **RF-055:** Exportar reportes a Excel o PDF.
- **RF-056:** Registrar auditoría de cambios relevantes.
- **RF-057:** Configurar parámetros institucionales.
- **RF-058:** Restringir el acceso a datos personales según autorización.

## 5. Reglas de negocio

### 5.1 Matrículas y sedes

- **RN-01:** Un estudiante puede tener varias matrículas históricas; cada una corresponde a periodo, ciclo y sede.
- **RN-02:** La matrícula tiene estados como pendiente, activa, retirada o finalizada.
- **RN-03:** No se duplica una matrícula activa en el mismo ciclo y periodo, salvo excepción formal.
- **RN-04:** Cada usuario accede solo a sedes y recursos autorizados.
- **RN-05:** Cambios de sede o grupo conservan historial y no sobrescriben datos anteriores.

### 5.2 Asistencia QR

- **RN-06:** El QR contiene un identificador aleatorio y opaco; nunca el DNI en texto plano.
- **RN-07:** El QR solo es válido si la credencial está activa y existe matrícula autorizada.
- **RN-08:** Se verifica sede, matrícula, clase y horario antes de registrar asistencia.
- **RN-09:** La puntualidad depende del horario y tolerancia configurada para cada clase.
- **RN-10:** No se duplica asistencia para un estudiante en la misma clase.
- **RN-11:** Correcciones requieren permiso y auditoría.
- **RN-12:** Carnés perdidos pueden revocarse y reemplazarse sin perder historial.
- **RN-13:** En modo QR, la falta se determina al cerrar la ventana de registro. En modo lista, se determina cuando el responsable confirma los estudiantes marcados como ausentes. Antes de ese cierre o confirmación, las asistencias siguen pendientes.
- **RN-14:** Un QR estático puede compartirse; se exige supervisión o verificación visual, sin asumir que el escaneo demuestra identidad física.

### 5.3 Notas y simulacros

- **RN-15:** Cada evaluación define su escala de calificación.
- **RN-16:** Los promedios usan ponderaciones configuradas y vigentes.
- **RN-17:** Las notas no publicadas son visibles solo para autorizados.
- **RN-18:** Modificaciones de notas publicadas conservan valor anterior, nuevo, responsable y motivo.
- **RN-19:** Cada simulacro define su esquema de puntuación (aciertos, errores, omisiones, penalizaciones si aplican).
- **RN-20:** Los rankings indican alcance y reglas de desempate.

### 5.4 Comunicaciones

- **RN-21:** Puede haber varios apoderados por estudiante; se definen destinatarios autorizados por tipo de mensaje.
- **RN-22:** Se respetan preferencias, autorizaciones y requisitos legales de comunicación.
- **RN-23:** Un evento no genera mensajes duplicados al mismo destinatario.
- **RN-24:** Una falla de mensajería no revierte la asistencia ya registrada.
- **RN-25:** Comunicados segmentables por sede, ciclo y grupo.
- **RN-26:** Cada intento de envío conserva destinatario, momento, contenido o referencia y resultado del proveedor.

## 6. Flujos principales

### 6.1 Alta y matrícula masiva

1. Secretaría descarga plantilla Excel.
2. Carga archivo y el sistema valida formato, DNI, duplicados, sede, ciclo y grupo.
3. Se muestra vista previa con errores por fila; no se importa silenciosamente información inválida.
4. Se confirma la importación válida y se registran las matrículas.
5. Se generan carnés QR descargables o imprimibles.
6. Se crean o habilitan accesos a los portales según política de la academia.

### 6.2 Asistencia por QR

1. Operador inicia sesión en el punto de control autorizado de una sede.
2. Escanea el carné mediante cámara o lector.
3. Backend valida credencial, matrícula, sede, sesión y duplicados.
4. Se presenta nombre y fotografía, si está autorizada, para verificación visual.
5. Se registra la hora y el estado (puntual/tarde).
6. Al cierre de la ventana de registro, el sistema determina ausencias.
7. Se generan notificaciones conforme a las reglas y preferencias.

**Decisión inicial:** un escaneo registra la asistencia del estudiante a una clase. Auxiliares o docentes autorizados operan el punto de escaneo y verifican visualmente la identidad con el carné y, cuando esté autorizada, la fotografía. La regla de horario y tolerancia se configura para las clases; el control de salida no está incluido en el MVP.

**Alternativa por lista:** el docente o auxiliar abre el grupo y la clase correspondiente, marca únicamente a los estudiantes ausentes y confirma. En ese momento, el sistema registra `FALTA` para los marcados y `PRESENTE` para los demás matriculados en esa clase. La lista no se considera cerrada si el responsable no confirma, y se muestra un resumen antes de guardar. Cada clase usa un método de pase (`QR` o `LISTA`) para evitar registros contradictorios; las correcciones posteriores requieren permiso y auditoría.

### 6.3 Registro y publicación de notas

1. Docente autorizado selecciona curso, grupo y evaluación.
2. Registra notas o importa archivo.
3. Sistema valida escala, duplicados y ponderaciones.
4. Coordinación o docente autorizado publica resultados.
5. Estudiantes y apoderados consultan calificaciones.
6. Las correcciones posteriores quedan auditadas.

### 6.4 Simulacros

1. Coordinación configura fecha, grupos, áreas y puntuación.
2. Se importan o registran resultados.
3. Se calculan puntajes y rankings con reglas de desempate.
4. Se revisan y publican resultados.
5. Se muestran tendencias por estudiante, grupo y sede.

### 6.5 Comunicados

1. Personal autorizado crea comunicado y selecciona destinatarios.
2. El sistema valida canales y destinatarios autorizados.
3. Se crea una campaña de envío asíncrono.
4. Se registra el resultado de cada intento y se reintentan fallos recuperables.

## 7. MVP — Versión 1.0

### 7.1 Incluido

- Sedes, ciclos, grupos y horarios.
- Estudiantes, apoderados, matrículas y carga masiva Excel.
- Personal, usuarios, roles y permisos por sede.
- Carnés QR, escaneo supervisado, puntualidad, faltas y justificaciones.
- Cursos, evaluaciones, notas, promedios y publicación.
- Simulacros con importación de puntajes, resultados y rankings.
- WhatsApp para alertas y comunicados, con plantillas e historial.
- Portales web de estudiantes y apoderados.
- Reportes básicos, auditoría y exportación.

### 7.2 Fuera del MVP / versión 2.0

- Motor completo de exámenes en línea y banco de preguntas.
- Lectura óptica automatizada de hojas de respuestas.
- Aplicación móvil Flutter nativa.
- Analítica predictiva con IA.
- Pensiones, caja, pagos, contabilidad y facturación electrónica.
- Materiales educativos o aula virtual completa.
- Biometría de personal.
- Integraciones externas no especificadas.
- Escaneo QR offline con sincronización diferida.

## 8. Arquitectura propuesta

**Estilo:** monolito modular, API REST, base de datos relacional centralizada y cliente web responsive.

```mermaid
flowchart TB
    A[Administración / Docentes] --> W[Frontend Angular + PrimeNG]
    B[Estudiantes / Apoderados] --> W
    C[Punto de control QR por sede] --> W
    W -->|HTTPS / API REST| API[Spring Boot - Monolito modular]
    API --> AUTH[Identidad y permisos]
    API --> MAT[Organización y matrículas]
    API --> ASI[Asistencias QR]
    API --> ACA[Notas y simulacros]
    API --> COM[Comunicaciones]
    API --> REP[Reportes y auditoría]
    API --> DB[(PostgreSQL)]
    COM --> OUT[(Outbox / trabajos persistentes)]
    OUT --> WORK[Procesador asíncrono]
    WORK --> WA[WhatsApp Business Cloud API]
```

### 8.1 Principios técnicos

- **Una plataforma para varias sedes:** la sede es una dimensión de autorización y filtrado; no se requiere una base por sede.
- **Monolito modular con MVC por capas:** paquetes `entity`, `config`, `service`, `repository`, `dto` y `controller`; organizar los casos de uso por dominio y evitar microservicios prematuros. Ver `docs/arquitectura-backend.md`.
- **Transacciones:** matrículas, asistencias y notas con restricciones e integridad en base de datos.
- **Idempotencia:** evitar duplicación por escaneos repetidos y reintentos de envío.
- **Outbox / jobs persistentes:** la mensajería se procesa de manera asíncrona sin bloquear operaciones académicas.
- **Seguridad:** permisos por rol, sede y recurso; sesiones y tokens protegidos; HTTPS.
- **Auditoría:** cambios de notas, asistencia, permisos y movimientos de matrícula.
- **QR revocable:** token aleatorio sin datos personales embebidos.
- **Conexión:** el MVP exige Internet para validar el QR; offline queda fuera del alcance.

## 9. Stack tecnológico propuesto

| Capa | Tecnología | Uso |
|---|---|---|
| Frontend | Angular 22 + PrimeNG 22 | Intranet y portales web responsive |
| Backend | Java 21 + Spring Boot | API REST, reglas de negocio, validaciones |
| Autenticación | Spring Security + JWT de acceso y renovación | Identidad y control de acceso |
| Persistencia | PostgreSQL + Spring Data JPA | Datos académicos relacionales |
| Migraciones | Flyway | Versionado del esquema |
| Excel | Apache POI | Importación y exportación masiva |
| QR | ZXing | Generación de códigos QR |
| Lectura QR | Librería web compatible con cámara / lector USB | Escaneo desde navegador |
| Mensajería | WhatsApp Business Cloud API | Alertas y comunicados con plantillas aprobadas |
| Procesos asíncronos | Jobs persistentes + patrón Outbox | Reintentos y seguimiento de mensajes |
| Reportes | Exportación Excel y generación PDF | Informes y fichas |
| Despliegue | Docker Compose + Nginx | Servicios y proxy HTTPS |
| Infraestructura | VPS Linux + backups externos | Operación centralizada multisede |
| Versionado / CI | Git + GitHub (CI opcional) | Control de código y despliegue |

**Nota:** son tecnologías recomendadas, no decisiones contractuales cerradas. Antes de implementar se revisarán versiones estables, soporte y compatibilidad de dependencias.

## 10. Modelo de datos conceptual inicial

| Dominio | Entidades tentativas |
|---|---|
| Institucional | `sede`, `aula`, `periodo_academico`, `ciclo`, `grupo`, `horario` |
| Personas | `persona`, `estudiante`, `apoderado`, `trabajador`, `estudiante_apoderado` |
| Matrículas | `matricula`, `historial_matricula`, `asignacion_grupo` |
| Seguridad | `usuario`, `rol`, `permiso`, `usuario_sede`, `auditoria` |
| Asistencia | `credencial_qr`, `sesion_asistencia`, `asistencia`, `justificacion` |
| Académico | `curso`, `docente_curso`, `evaluacion`, `calificacion` |
| Simulacros | `simulacro`, `esquema_puntuacion`, `resultado_simulacro` |
| Comunicaciones | `plantilla_mensaje`, `comunicado`, `notificacion`, `intento_envio` |

### 10.1 Relaciones clave

- `persona` y `usuario` son distintos: una persona puede existir sin credenciales.
- Un apoderado puede estar vinculado a varios estudiantes; un estudiante puede tener varios apoderados.
- Un estudiante puede tener múltiples matrículas históricas.
- Una matrícula se vincula a periodo, ciclo, sede y grupo, preservando cambios históricos.
- Una credencial QR puede revocarse y regenerarse sin alterar asistencias pasadas.
- Las evaluaciones pertenecen a un contexto académico concreto; sus calificaciones se vinculan a matrículas o estudiantes autorizados.

## 11. Requisitos no funcionales propuestos

| Área | Objetivo inicial a validar |
|---|---|
| Rendimiento | Respuesta menor a 2 s para consultas comunes bajo carga normal |
| Concurrencia | Probar 50–100 usuarios simultáneos inicialmente |
| Disponibilidad | Objetivo de 99,5 % mensual, sujeto a infraestructura y soporte |
| Seguridad | HTTPS, hash seguro de contraseñas, permisos por sede y recurso |
| Protección de datos | Acceso mínimo, autorizaciones y retención definida, especialmente datos de menores |
| Respaldo | Backup diario y restauración probada periódicamente |
| Auditoría | Trazabilidad de cambios de notas, asistencias y accesos |
| Escalabilidad | Agregar sedes sin rediseño de la solución |
| Usabilidad | Interfaz responsive para computadora, tablet y celular |
| Integridad | Transacciones, validaciones y restricciones de unicidad |

Estos valores son **metas preliminares**, no resultados de pruebas ni compromisos de servicio.

## 12. Consideraciones legales y operativas

- Aplicar la normativa peruana vigente sobre protección de datos personales, especialmente al tratar información de menores, DNI, fotografías y contactos familiares.
- Definir quién autoriza el tratamiento de datos y quién puede acceder a ellos.
- Mantener políticas de privacidad, acceso, conservación y eliminación de información.
- WhatsApp Business Cloud API puede requerir verificación/configuración de negocio, plantillas aprobadas, condiciones de consentimiento y generar costos variables por mensajería.
- Establecer responsable institucional de datos, procedimientos ante incidencias y soporte técnico.
- Mantener copias de seguridad fuera del VPS y verificar su restauración.

## 13. Cronograma orientativo

| Etapa | Semanas | Entregable |
|---|---|---|
| Análisis, prototipos y diseño de BD | 1–2 | Requisitos validados, flujos, esquema inicial |
| Seguridad, sedes y matrículas | 3–5 | Base institucional y registro de estudiantes |
| Carnés QR y asistencias | 6–7 | Control de ingreso y reportes básicos |
| Notas y simulacros | 8–10 | Evaluaciones, calificaciones y rankings |
| Notificaciones y portales | 11–13 | WhatsApp y acceso de familias |
| Reportes, pruebas y despliegue | 14–16 | MVP probado y desplegado |

**Estimación:** 10–16 semanas para el MVP, con una planificación de referencia de 16 semanas y un desarrollador principal. El tiempo real dependerá de la validación de requisitos, pruebas, integraciones y disponibilidad del equipo.

## 14. Dependencias, riesgos y decisiones pendientes

| Tema | Decisión inicial registrada | Alcance / condición |
|---|---|---|
| Unidad de asistencia | Un registro de asistencia por cada clase. | Definir horario, tolerancia y tratamiento de clases consecutivas. |
| Identificación QR | Auxiliares o docentes autorizados operan el escaneo y verifican visualmente al estudiante. | Fotografía solo si está autorizada; QR no prueba identidad por sí solo. |
| Simulacros | Carga inicial de resultados mediante Excel. | Corrección automática de respuestas fuera del MVP. |
| Notas | Una escala institucional única. | Precisar escala numérica, redondeos y ponderaciones con coordinación. |
| Notificaciones | WhatsApp para asistencia, resultados y comunicados. | Configurar destinatarios autorizados, preferencias, segmentación y proveedor. |
| Varias sedes | Se permite cambio de sede durante el ciclo con autorización. | Secretaría registra el movimiento y se conserva historial. |
| Apoderados | Secretaría define destinatarios por estudiante y tipo de aviso. | Respetar autorizaciones, preferencias y requisitos aplicables. |
| Carnés | Carné QR imprimible; reposición revoca la credencial anterior. | La academia imprime y entrega; se mantiene historial de credenciales. |
| Migración | Se prevé migrar desde el respaldo MariaDB existente y complementar/cargar información desde Excel. | Revisar el SQL real, calidad, mapeos y plantillas; no migrar contraseñas en texto legible. |
| Infraestructura | Responsable de dominio, VPS y mantenimiento aún por definir. | Acordar titularidad, costos, soporte y backups antes del despliegue. |

### 14.1 Decisiones operativas para la asistencia por clase

- Cada estudiante puede tener como máximo un registro por clase y matrícula activa. Reescaneos de la misma clase no duplican la asistencia.
- Auxiliares o docentes autorizados realizan el escaneo en un punto asociado a una sede. El backend valida credencial activa, matrícula, sede, clase y ventana horaria.
- Como alternativa, el responsable puede elegir el pase por lista para una clase: se muestra el padrón de matriculados, marca solo las faltas y confirma. Los no marcados se registran presentes al confirmar; antes de confirmar, nadie adquiere estado definitivo ni se envían avisos.
- Cada clase usa un método de pase (`QR` o `LISTA`). El método y el responsable quedan registrados; cambiar un resultado confirmado requiere corrección autorizada con auditoría.
- La tardanza se determina automáticamente con el horario y tolerancia en el modo QR. En el pase por lista, una tardanza requiere una marca explícita o corrección autorizada; no se infiere de los no marcados. La falta en modo QR se determina al terminar la ventana de registro.
- El control de salida no forma parte de la decisión actual; se reconsiderará si la operación lo requiere.

### 14.2 Decisiones para notas, comunicaciones y migración

- Se utiliza una escala institucional única. Falta precisar sus valores, redondeos y cómo se configuran las ponderaciones con coordinación académica.
- Simulacros se registran o importan desde Excel en el MVP; las reglas de puntuación y desempate se configuran por simulacro.
- Los avisos automáticos cubren asistencias, tardanzas, faltas y resultados publicados. Los comunicados se crean por personal autorizado y se envían por WhatsApp con segmentación por sede, ciclo o grupo.
- Secretaría administra qué apoderados están autorizados para cada categoría de aviso. Se conserva el historial de envíos.
- La migración contempla el respaldo MariaDB y hojas Excel. Se hará mapeo y revisión de calidad antes de cargar; no se trasladarán contraseñas en texto legible ni campos de contraseña original.

### 14.3 Decisiones de operación e infraestructura

- El traslado de sede durante un ciclo requiere autorización y registro histórico, sin sobrescribir la asignación previa.
- El carné se entrega como formato imprimible. Si se repone, la credencial previa se revoca y el historial de asistencia permanece asociado al estudiante.
- La academia será responsable de disponer de dominio y VPS y designar a una persona responsable del mantenimiento técnico. Costos, proveedor, niveles de soporte y calendario de backups siguen por concretar.

### 14.4 Validaciones aún necesarias

- Establecer horarios/tolerancias por clase y definir el tratamiento de clases consecutivas o turnos que cruzan medianoche.
- Validar con coordinación la escala de notas, redondeos, ponderaciones y permisos de publicación/corrección.
- Acordar las columnas y formatos de plantillas para estudiantes, matrículas y resultados de simulacros.
- Revisar el respaldo MariaDB original y elaborar reglas de limpieza y correspondencia antes de cualquier migración.
- Determinar proveedor y condiciones de WhatsApp Business, consentimiento por contacto, plantillas, costos y tratamiento de fallos.
- Definir responsable técnico e institucional de dominio, VPS, backups externos, restauración periódica y soporte.

### 14.5 Decisión inicial de autenticación

- Se usarán JWT firmados de corta duración para acceder a la API y tokens de renovación revocables, con rotación al renovar.
- El backend validará firma, emisor, audiencia y expiración; también comprobará permisos vigentes por operación, recurso y sede.
- Los tokens de renovación se almacenarán de forma protegida y podrán invalidarse al cerrar sesión, cambiar credenciales o desactivar una cuenta.
- Para los portales web se propone mantener el token de acceso en memoria y la renovación mediante cookie HttpOnly, Secure y SameSite; se definirá protección CSRF para el endpoint de renovación.
- Duraciones exactas, política de sesiones simultáneas y algoritmo/gestión de claves se definirán en el diseño de seguridad.

## 15. Criterios mínimos de aceptación del MVP

1. Un administrador crea dos sedes y un usuario de sede A no accede indebidamente a datos de sede B.
2. Secretaría importa estudiantes desde Excel, revisa errores por fila y evita duplicados.
3. Se matricula un estudiante, se genera su QR y se registra su asistencia con horario y sede correctos.
4. Un segundo escaneo de la misma sesión no duplica el registro.
5. Se revoca un QR y deja de funcionar; el historial anterior permanece.
6. Un docente autorizado registra notas; el portal solo muestra las publicadas.
7. Un simulacro importa puntajes y produce un ranking coherente con sus reglas.
8. Un apoderado ve exclusivamente la información de los estudiantes vinculados.
9. Un evento académico genera un mensaje según reglas, sin duplicación y con seguimiento del envío.
10. Se generan reportes por sede y se realiza una restauración de respaldo de prueba.

## 16. Propuesta de próximos entregables

1. Acta de levantamiento de requisitos y decisiones pendientes.
2. Especificación funcional validada con Marcos y la academia.
3. Historias de usuario y backlog priorizado por módulo.
4. Diagramas de procesos, casos de uso y entidad-relación.
5. Prototipos UI/UX de intranet, portales y punto de asistencia.
6. Arquitectura detallada, estructura de repositorios y contratos API.
7. Plan de pruebas, despliegue, soporte y presupuesto por fases.

---

**Conclusión:** SIGA se propone como una plataforma web académica multisede con control de asistencia QR, matrículas, notas, simulacros, portales y mensajería automatizada. El MVP es viable con una arquitectura de monolito modular, pero las decisiones operativas pendientes deben validarse antes de fijar presupuesto, cronograma contractual y desarrollo definitivo.
