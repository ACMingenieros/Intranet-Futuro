# Backend — cuarta entrega: trazabilidad y acceso a sede

La migración V5 añade `asignado_por` y `revocado_por` a `usuario_sede`. Las operaciones de asignación y revocación guardan al administrador autenticado, junto a las fechas ya existentes. Las filas creadas antes de V5 conservan esos actores como `null`.

`GET /api/usuarios/{usuarioId}/sedes` muestra los identificadores de los administradores que hicieron cada cambio. El backend comprueba que el actor continúe activo y tenga rol `ADMIN` antes de modificar una asignación.

`GET /api/sedes/{sedeId}` devuelve una sede al administrador o al personal que tenga una asignación vigente a ella. Un usuario sin asignación recibe 403. La lista y la consulta individual comprueban el estado actual del usuario en la base de datos, por lo que una revocación surte efecto sin esperar al vencimiento del JWT.

Esta entrega cubre la autorización del recurso sede. Los módulos académicos futuros deberán aplicar el control correspondiente a su operación y recurso. La auditoría de otros cambios administrativos sigue pendiente.

## Comprobación manual

Con un docente y una sede temporales, la consulta individual respondió 403 antes de asignar, 200 al asignar y 403 tras revocar. El historial devolvió el mismo administrador en `asignadoPor` y `revocadoPor`. Los datos de la prueba se eliminaron.
