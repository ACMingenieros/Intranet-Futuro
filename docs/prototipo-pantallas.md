# Prototipo de pantallas SIGA

La fase actual prioriza la revisión visual y los flujos de navegación del frontend. Angular usa exclusivamente datos ficticios incluidos en el proyecto. El botón «Explorar prototipo» abre la vista previa sin autenticar ni llamar a la API.

El panel usa una paleta cálida de tonos neutros. La barra lateral usa un rojo inspirado en el logo institucional, con iconos en módulos y submódulos desplegables. Al seleccionar un submódulo se actualiza la ruta visual dentro de la vista previa. Organización tiene pantallas diferenciadas para Sedes, Períodos y ciclos, y Grupos y horarios. Están disponibles además estudiantes, apoderados, matrículas, personal, asistencia, gestión académica, Mataderos, comunicaciones, portales, reportes y configuración. Algunas de estas secciones todavía comparten una pantalla general del módulo. Los botones de alta muestran un formulario de muestra sin guardado.

## Mataderos

El término «Mataderos» representa los exámenes de práctica. El diseño se apoya en `docs/analisis-base-de-datos.md`: `examen` aporta la programación, fecha, ciclo, cantidad de preguntas y alternativas; `detalleexamen` aporta estudiante, tipo de prueba, buenas, malas, no contestadas y puntaje; `puntaje` representa el esquema de calificación. Los datos visibles son ficticios.

- **Programación:** muestra mataderos por ciclo, fecha, preguntas, alternativas y estado.
- **Resultados:** permite elegir matadero, buscar por nombre o DNI y ordenar por puntaje. Todo ocurre en memoria.
- **Esquemas de puntaje:** calcula una estimación local con respuestas buenas, malas y omitidas, puntos por buena y penalización por mala; advierte si el total de respuestas no coincide con el número de preguntas. La base antigua contiene campos A–E cuyo significado aún debe verificarse antes de convertirlos en reglas reales.
- **Ranking y evolución:** ordena resultados de ejemplo por puntaje. La gráfica de evolución es ilustrativa. El desempate y el alcance por sede quedan pendientes de definición.
- **Importar Excel:** permite seleccionar un archivo y ver su nombre. No lee, valida, carga ni guarda resultados aún.

El contenedor frontend arranca de forma independiente y no tiene proxy hacia la API. El backend existente se conserva en el repositorio para retomarlo después de acordar las pantallas y sus reglas de interacción.

## Revisión pendiente de producto

- Confirmar diseño de cada formulario y sus campos obligatorios.
- Definir navegación y vistas específicas para cada rol y submódulo.
- Precisar la fórmula institucional de puntaje, los campos A–E heredados y las reglas de desempate.
- Definir plantilla de Excel, validación, deduplicación y publicación de resultados.
- Sustituir los datos de ejemplo por contratos de API cuando se retome la integración.
