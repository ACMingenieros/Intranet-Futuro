# Intranet Futuro (SIGA)

Intranet de la Academia Preuniversitaria Futuro: asistencia por DNI, mataderos, alumnos, pagos y registro de actividad.
Angular 22 + Spring Boot 4.1.2 (Java 21) + PostgreSQL. nginx sirve la intranet y reenvía `/api` al backend; cada parte va en su contenedor.

## Arrancar

### Opción A: con Docker Desktop (recomendada)

1. Abre Docker Desktop.
2. En la carpeta del proyecto ejecuta `docker compose up -d --build`. La primera vez tarda varios minutos y necesita internet.
3. Se abre `http://localhost:8080`.

### Opción B: sin Docker

Requiere JDK 21 o superior, Node.js 24 LTS y PostgreSQL instalado. Crea la base `siga` y arranca el servidor con las variables de la sección Desarrollo.

### Primer ingreso

Usuario `superadmin`. La contraseña temporal está en el archivo `.env` (línea `BOOTSTRAP_ADMIN_PASSWORD`). Debes crear ese archivo tú: ya no hay script que lo genere.
El sistema obliga a cambiarla. No compartas `.env`.

## Puesta en marcha

1. **Configuración**: nombre de la academia. Si quieres explorar, «Cargar datos de ejemplo» (solo con el sistema vacío) y después «Quitar».
2. **Aulas y ciclos**: el nombre del aula dice turno y local. Define hora de entrada y tolerancia: con eso se decide la tardanza.
3. **Estudiantes**: registra o importa desde Excel.
4. **Roles y permisos**: crea los roles que necesites (por ejemplo director, secretaría, auxiliar). Luego, en **Usuarios**, crea a cada persona con su rol; si el rol no trabaja con todas las aulas, asígnale las suyas. Detalle en `docs/roles-y-permisos.md`.
   Cada estudiante registrado recibe su acceso al portal: usuario y contraseña inicial = su número de documento (el portal le pide cambiarla, sin obligarlo).
5. **Pagos > Configuración**: monto y día de pago. Con monto 0 no se generan cuotas.
6. El auxiliar entra con su usuario, abre **Marcar asistencia** y deja la pantalla a la vista. Para cerrarla se pide su contraseña.

## Usar en tablets u otras PC de la red local

En `.env` cambia `APP_BIND=0.0.0.0`, vuelve a ejecutar el arranque y entra desde la otra máquina a `http://IP-DE-ESTA-PC:8080`
(permite el puerto en el firewall de Windows).

Con HTTP las contraseñas viajan sin cifrar. Sirve para una red propia y cerrada; no la uses en un Wi-Fi compartido con alumnos
ni la publiques en internet sin HTTPS (y entonces `REFRESH_COOKIE_SECURE=true`).

## Respaldos

**Pendiente:** el script de respaldo diario (`respaldar.bat`) se quitó del repositorio y aún no hay un reemplazo probado. Mientras tanto no hay respaldo automático. Cuando exista, guarda las copias fuera de esa PC.
El botón «Exportar todo» genera un Excel para consulta; no sirve para restaurar.

Restaurar en PowerShell (reemplaza el contenido actual de la base):

```powershell
docker compose stop app
docker compose cp respaldos\ARCHIVO.dump postgres:/tmp/restaurar.dump
docker compose exec -T postgres sh -c 'pg_restore -U $POSTGRES_USER -d $POSTGRES_DB --clean --if-exists --single-transaction /tmp/restaurar.dump'
docker compose start app
```

Sin Docker usa `pg_dump` y `pg_restore` de tu instalación.

## Comandos útiles (Docker)

```bash
docker compose logs -f app
docker compose down                        # apaga y conserva los datos
docker compose --profile admin up -d       # añade pgAdmin en http://localhost:5050
```

No uses `docker compose down -v`: borra la base de datos.
La base de esta versión usa el volumen `siga_datos`. El volumen de la versión anterior (`postgres_data`) no se toca ni se usa.

## Control de cambios

Cada cambio al proyecto se hace commit en la rama `Marcos`, con una descripción breve de lo que se hizo en español (por ejemplo: `feat: foto del alumno en el panel`).
Después se sube a `origin/Marcos`. No se commitean `.env`, respaldos ni claves.

## Desarrollo

- Servidor: `backend/`, con las variables `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD`, `JWT_SECRET` y `BOOTSTRAP_ADMIN_PASSWORD`; `mvnw spring-boot:run`.
- Interfaz: `frontend/`, `npm ci` y `npm start` (http://localhost:4200, redirige `/api` al puerto 8080). Pruebas: `npm test`.
- Pruebas de la API: `python pruebas/api_test.py http://localhost:8080`, siempre contra una base vacía y nunca contra la real (se detiene si encuentra aulas o estudiantes). Las instrucciones están al inicio del archivo.
- Reglas del negocio: `docs/intranet-academia.md`. Roles, permisos y portal del estudiante: `docs/roles-y-permisos.md`.

## Si se pierde la contraseña del superadministrador

Otro superadministrador puede restablecerla. Si no hay otro: en la base ejecuta `UPDATE usuario SET activo = FALSE WHERE rol_id = (SELECT id FROM rol WHERE superadmin);`,
cambia en `.env` `BOOTSTRAP_ADMIN_LOGIN` por un usuario nuevo (y la contraseña) y reinicia.
