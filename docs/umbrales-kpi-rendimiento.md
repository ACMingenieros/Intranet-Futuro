# Umbrales iniciales de calidad y rendimiento — SIGA

**Estado:** propuesta para validar en staging. Estos valores son metas iniciales, no resultados medidos ni compromisos de servicio.

| Indicador | Umbral inicial | Medición |
|---|---|---|
| Consultas habituales | p95 ≤ 2 s | Latencia por operación de API bajo carga objetivo. |
| Registro de asistencia QR por clase | p95 ≤ 1 s; p99 ≤ 2 s | Desde solicitud hasta confirmación persistida. |
| Errores inesperados | < 1 % | Solicitudes fallidas bajo carga objetivo; excluir errores de validación esperados. |
| Asistencias duplicadas o perdidas | 0 | Comparar solicitudes aceptadas y registros persistidos por estudiante y clase. |
| Acceso indebido entre sedes o familias | 0 | Casos de autorización con usuarios de distintas sedes y apoderados. |
| Iteraciones descartadas en k6 | 0 | Métrica `dropped_iterations` en la carga objetivo. |
| Recuperación después de un pico | ≤ 2 min | Tiempo hasta volver a latencias y errores normales. |
| Notificaciones pendientes | Sin crecimiento sostenido | Profundidad y antigüedad de la cola/outbox durante la prueba. |
| Recursos del servidor | Sin saturación sostenida | CPU, memoria, conexiones PostgreSQL y memoria de JVM durante la prueba. |

## Carga inicial propuesta

| Escenario | Parámetros iniciales |
|---|---|
| Carga mínima | 1–5 usuarios virtuales durante 2 min. |
| Carga normal | 25 y 50 usuarios virtuales, 10 min por nivel. |
| Carga objetivo | 100 usuarios virtuales durante 20 min. |
| Estrés | Escalones de 100, 150 y 200 usuarios virtuales. |
| Pico QR | Aumentar rápidamente los escaneos por segundo al inicio de clases. |
| Duración prolongada | 1–2 horas de carga normal. |
| Recuperación | Reducir la carga después del estrés y medir el retorno a la normalidad. |

Los usuarios virtuales representan sesiones concurrentes; no equivalen a solicitudes por segundo. Para el pico QR se configurará además una tasa de llegada en k6. Se ajustarán los parámetros con los horarios reales, la cantidad de sedes, aulas y estudiantes. Las pruebas usarán datos sintéticos y un generador de carga separado del servidor evaluado.

Cada ejecución conservará versión/commit, escenario, duración, tamaño de datos, recursos del servidor, p95/p99 por operación, tasa de errores, iteraciones descartadas y resultado de los umbrales. Los cálculos académicos y KPI de negocio se comprobarán con datos de resultado esperado.

Referencias: [escenarios de k6](https://grafana.com/docs/k6/latest/using-k6/scenarios/), [umbrales](https://grafana.com/docs/k6/latest/using-k6/thresholds/) e [iteraciones descartadas](https://grafana.com/docs/k6/latest/using-k6/scenarios/concepts/dropped-iterations/).
