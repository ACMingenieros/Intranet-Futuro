# Prototipo de pantallas SIGA

La fase actual prioriza la revisión visual y los flujos de navegación del frontend. Angular usa exclusivamente datos ficticios incluidos en el proyecto. El botón «Explorar prototipo» abre la vista previa sin autenticar, guardar información, escanear códigos ni llamar a la API.

Pantallas navegables: resumen, organización, estudiantes, apoderados, matrículas, personal y accesos, asistencia por lista y QR, cursos y notas, simulacros, comunicaciones, portales de estudiante y apoderado, reportes, configuración y auditoría. Los botones de alta muestran un formulario de muestra sin guardado. Las casillas de asistencia, filtros y pestañas solo cambian la presentación local.

El contenedor frontend arranca de forma independiente y no tiene proxy hacia la API. El backend existente se conserva en el repositorio para retomarlo después de acordar las pantallas y sus reglas de interacción.

## Revisión pendiente de producto

- Confirmar diseño de cada formulario y sus campos obligatorios.
- Definir navegación y vistas específicas para cada rol.
- Revisar contenidos y jerarquía de los reportes y portales.
- Sustituir los datos de ejemplo por contratos de API cuando se retome la integración.
