# Arquitectura del backend — MVC por capas

**Decisión:** SIGA usará una aplicación Spring Boot organizada en capas MVC. La API REST es la interfaz de entrada; los módulos académicos se desarrollarán dentro del mismo monolito.

```text
pe.academiafuturo.siga
├── config       configuración de seguridad y componentes
├── controller   endpoints HTTP
├── dto          solicitudes y respuestas de la API
├── entity       entidades JPA
├── repository   acceso a PostgreSQL
└── service      casos de uso y reglas de negocio
```

Flujo habitual: **controller → service → repository → PostgreSQL**. El controller recibe y valida DTO; el service aplica permisos, reglas y transacciones; el repository consulta o persiste entidades. Las respuestas se transforman de entidades a DTO antes de salir de la API. `config` reúne la configuración compartida, incluida la seguridad JWT.

Una entidad JPA representa datos persistidos y sus relaciones; no se devuelve directamente como respuesta HTTP. Las operaciones del service se agruparán por dominio (matrículas, asistencia, notas, simulacros, comunicaciones) para mantener separados los casos de uso. Los permisos por rol, sede y recurso se comprueban en el backend.

Los paquetes base ya existen en `backend/src/main/java/pe/academiafuturo/siga/`. Se llenarán conforme se implemente cada módulo, sin crear clases vacías de negocio.