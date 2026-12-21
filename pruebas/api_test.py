#!/usr/bin/env python3
"""Pruebas de la API del SIGA contra una base VACÍA. Solo usa la biblioteca estándar de Python 3.9 o superior.

Crea usuarios, estudiantes, pagos y notas de mentira: nunca la ejecutes contra la base real. Por seguridad se
detiene si el sistema ya tiene aulas o estudiantes.

    BOOTSTRAP_ADMIN_PASSWORD=... python pruebas/api_test.py http://localhost:8080

Para probar también el bloqueo del panel por tiempo hace falta entrar
a la base; indica el comando en SIGA_PSQL, por ejemplo: SIGA_PSQL="psql -h localhost -U siga_app siga_pruebas"
"""
import collections
import io
import json
import os
import shlex
import struct
import subprocess
import sys
import threading
import time
import urllib.error
import urllib.request
import zipfile
import zlib
from datetime import date, timedelta

BASE = (sys.argv[1] if len(sys.argv) > 1 else "http://localhost:8080").rstrip("/")
PSQL = os.environ.get("SIGA_PSQL")
CLAVE = "Clave-de-prueba-1"
resultados = {"bien": 0, "mal": 0, "omitidas": 0}


def revisar(nombre, condicion, detalle=""):
    resultados["bien" if condicion else "mal"] += 1
    print(("  bien  " if condicion else "  MAL   ") + nombre + ("" if condicion else f"  -> {str(detalle)[:220]}"))


def sql(texto):
    salida = subprocess.run([*shlex.split(PSQL), "-AtXc", texto], capture_output=True, text=True, check=True)
    return salida.stdout.strip()


class Cliente:
    def __init__(self):
        self.token = self.cookie = None

    def pedir(self, metodo, ruta, cuerpo=None, crudo=None, tipo="application/json", cabeceras=None):
        h = {"Origin": BASE, "Content-Type": tipo, **(cabeceras or {})}
        if self.token:
            h["Authorization"] = "Bearer " + self.token
        if self.cookie:
            h["Cookie"] = self.cookie
        datos = crudo if crudo is not None else None if cuerpo is None else json.dumps(cuerpo).encode()
        try:
            r = urllib.request.urlopen(urllib.request.Request(BASE + "/api" + ruta, datos, h, method=metodo), timeout=120)
        except urllib.error.HTTPError as error:
            r = error
        texto = r.read()
        if r.headers.get("Set-Cookie"):
            self.cookie = r.headers["Set-Cookie"].split(";")[0]
        try:
            return r.status, json.loads(texto) if texto else None
        except ValueError:
            return r.status, texto

    def get(self, ruta):
        return self.pedir("GET", ruta)

    def post(self, ruta, cuerpo=None, **k):
        return self.pedir("POST", ruta, {} if cuerpo is None and "crudo" not in k else cuerpo, **k)

    def put(self, ruta, cuerpo):
        return self.pedir("PUT", ruta, cuerpo)

    def delete(self, ruta):
        return self.pedir("DELETE", ruta)


def entrar(login, clave=CLAVE, **k):
    c = Cliente()
    estado, r = c.post("/auth/login", {"login": login, "clave": clave}, **k)
    c.token = r["accessToken"] if estado == 200 else None
    c.estado = estado
    return c


def a_la_vez(funciones):
    salida = [None] * len(funciones)
    hilos = [threading.Thread(target=lambda i=i: salida.__setitem__(i, funciones[i]())) for i in range(len(funciones))]
    for h in hilos:
        h.start()
    for h in hilos:
        h.join()
    return salida


def codigos(respuestas):
    return collections.Counter(r[0] for r in respuestas)


def png(ancho, alto):
    trozo = lambda t, d: struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d))
    z = zlib.compressobj(9)
    fila = b"\0" * (1 + ancho * 3)
    puntos = b"".join(z.compress(fila) for _ in range(alto)) + z.flush()
    return (b"\x89PNG\r\n\x1a\n" + trozo(b"IHDR", struct.pack(">IIBBBBB", ancho, alto, 8, 2, 0, 0, 0))
            + trozo(b"IDAT", puntos) + trozo(b"IEND", b""))


def subir_foto(cliente, alumno, contenido):
    cuerpo = (b'--X\r\nContent-Disposition: form-data; name="foto"; filename="a.png"\r\nContent-Type: image/png\r\n\r\n'
              + contenido + b"\r\n--X--\r\n")
    return cliente.post(f"/alumnos/{alumno}/foto", crudo=cuerpo, tipo="multipart/form-data; boundary=X")


# ---------- Preparación ----------
temporal = os.environ.get("BOOTSTRAP_ADMIN_PASSWORD", "")
admin = entrar("superadmin", temporal)
if admin.estado != 200:
    sys.exit("No se pudo entrar como superadmin con BOOTSTRAP_ADMIN_PASSWORD. ¿La base está recién creada?")
admin.post("/auth/clave", {"actual": temporal, "nueva": CLAVE})
if admin.get("/aulas")[1] or admin.get("/alumnos")[1]:
    sys.exit("La base ya tiene aulas o estudiantes: estas pruebas solo se ejecutan sobre una base vacía.")

PERMISOS = {
    "Secretaría": ["AULAS_VER", "TODAS_LAS_AULAS", "HORARIOS_GESTIONAR", "ALUMNOS_VER", "ALUMNOS_GESTIONAR", "ALUMNOS_ACCESO",
                   "APODERADOS", "ASISTENCIA_VER", "JUSTIFICACION_CREAR", "PAGOS_VER", "PAGOS_GESTIONAR"],
    "Dirección": ["AULAS_VER", "TODAS_LAS_AULAS", "ALUMNOS_VER", "MATADERO_VER", "MATADERO_GESTIONAR", "MATADERO_RESPUESTAS", "BITACORA"],
    "Coordinación": ["AULAS_VER", "ALUMNOS_VER", "ALUMNOS_GESTIONAR", "ALUMNOS_ELIMINAR", "ALUMNOS_ACCESO", "ASISTENCIA_VER",
                     "JUSTIFICACION_RESOLVER"],
    "Reportes": ["ALUMNOS_VER", "REPORTES"],
    "Solo exporta": ["EXPORTAR_TODO"],
    "Auxiliar del turno de la tarde con nombre muy largo": ["AULAS_VER", "ALUMNOS_VER", "PANEL", "ASISTENCIA_VER", "ASISTENCIA_CORREGIR"],
}
hoy = date.fromisoformat(admin.get("/inicio")[1]["fecha"])
aula = {n: admin.post("/aulas", {"nombre": n, "horaEntrada": "00:00", "toleranciaMin": 180})[1]["id"] for n in ("Aula A", "Aula B")}
condicion = admin.get("/condiciones")[1][0]
personal = {}
for i, (nombre, permisos) in enumerate(PERMISOS.items()):
    rol = admin.post("/roles", {"nombre": nombre, "permisos": permisos})[1]["id"]
    clave = nombre.split()[0].lower().translate(str.maketrans("áéíó", "aeio"))
    admin.post("/usuarios", {"login": clave, "nombre": nombre, "rolId": rol, "aulaIds": [aula["Aula A"]], "clave": "Temporal-123"})
    c = entrar(clave, "Temporal-123")
    revisar(f"entra una persona con el rol «{nombre}»", c.estado == 200, c.estado)
    if c.estado == 200:
        c.post("/auth/clave", {"actual": "Temporal-123", "nueva": CLAVE})
    personal[clave] = c
sec, dire, coord, rep, exporta, aux = personal.values()


def alumno(dni, en, tipo="DNI", quien=None, **mas):
    datos = {"tipoDocumento": tipo, "dni": dni, "nombres": "Prueba " + dni, "apellidos": "Alumno", "condicion": condicion,
             "aulaId": aula[en], "fechaAlta": str(hoy - timedelta(days=20)), "mensualidad": 150, **mas}
    return (quien or sec).post("/alumnos", datos), datos


ids = {}
for n in range(1, 7):
    ids[f"0000000{n}"] = alumno(f"0000000{n}", "Aula A" if n <= 4 else "Aula B")[0][1]["id"]
ids["001234567"] = alumno("001234567", "Aula A", "CE")[0][1]["id"]
ids["AB12345"] = alumno("AB12345", "Aula A", "PASAPORTE")[0][1]["id"]
clase = {"desde": str(hoy - timedelta(days=20)), "hasta": str(hoy + timedelta(days=20)), "dias": [1, 2, 3, 4, 5, 6, 7],
         "aulas": list(aula.values()), "horaInicio": "00:00", "horaFin": "23:59"}
revisar("se programan clases", sec.post("/horarios/clases", clase)[0] in (200, 201, 204))

# ---------- Alcance por aula ----------
print("\nUna persona sin «todas las aulas» no toca alumnos de otras aulas")
ajeno = ids["00000005"]
datos = alumno("00000005", "Aula B", quien=Cliente())[1]
revisar("no edita", coord.put(f"/alumnos/{ajeno}", {**datos, "telefono": "999888777"})[0] == 403)
revisar("no trae uno ajeno a su aula", coord.put(f"/alumnos/{ajeno}", {**datos, "aulaId": aula["Aula A"]})[0] == 403)
revisar("no manda uno suyo a un aula ajena", coord.put(f"/alumnos/{ids['00000001']}", {**datos, "dni": "00000001"})[0] == 403)
revisar("no registra en un aula ajena", alumno("00000090", "Aula B", quien=coord)[0][0] == 403)
revisar("no elimina", coord.delete(f"/alumnos/{ajeno}")[0] == 403)
revisar("no restablece la contraseña del portal", coord.post(f"/alumnos/{ajeno}/acceso")[0] == 403)
revisar("sí edita uno suyo", coord.put(f"/alumnos/{ids['00000001']}", {**datos, "dni": "00000001", "nombres": "Editado", "aulaId": aula["Aula A"]})[0] == 204)
tabla = [["DNI", "Nombres", "Apellidos", "Condición", "Aula"], ["00000005", "Cambiado", "Alumno", condicion, "Aula B"]]
revisar("no importa cambios de otra aula", coord.post("/importar/alumnos", {"filas": tabla, "confirmar": False})[1]["errores"] == 1)
ayer = str(hoy - timedelta(days=1))
sec.post("/justificaciones", {"alumnoId": ajeno, "fecha": ayer, "motivo": "Cita médica"})
pendientes = [j["id"] for j in sec.get("/justificaciones")[1] if j["estado"] == "PENDIENTE"]
revisar("no resuelve justificaciones de otra aula",
        pendientes and coord.post(f"/justificaciones/{pendientes[0]}/resolver", {"aprobar": True})[0] == 403)
estado, archivo = rep.get("/exportar/alumnos")
if estado == 200:
    libro = zipfile.ZipFile(io.BytesIO(archivo))
    hojas = "".join(libro.read(n).decode() for n in libro.namelist() if n.startswith("xl/worksheets/") or "sharedStrings" in n)
revisar("su Excel de estudiantes trae solo sus aulas", estado in (200, 403) and (estado == 403 or "00000005" not in hojas), estado)
revisar("y no trae montos si no ve pagos", estado == 403 or "Mensualidad" not in hojas)
revisar("quien solo exporta puede exportar e ir a Inicio", exporta.get("/exportar/todo")[0] == 200 and exporta.get("/inicio")[0] == 200)

# ---------- Panel de marcado ----------
print("\nPanel de marcado")
revisar("se abre con la contraseña", aux.post("/panel/abrir", {"aulaIds": [aula["Aula A"]], "clave": CLAVE})[0] == 204)
revisar("con el panel abierto no se ven los alumnos", aux.get("/alumnos")[0] == 403)
marcas = a_la_vez([lambda n=n: aux.post("/panel/marcar", {"dni": f"0000000{n % 4 + 1}"}) for n in range(24)])
cuenta = collections.Counter(r[1]["resultado"] for r in marcas if r[0] == 200)
revisar("24 marcas de 4 alumnos a la vez dejan 4 registros", cuenta["YA_MARCADO"] == 20 and sum(cuenta.values()) == 24, cuenta)
revisar("marca con CE y pasaporte", all(aux.post("/panel/marcar", {"dni": d})[1]["resultado"] in ("ASISTIO", "TARDANZA") for d in ("001234567", "ab12345")))
revisar("no reconoce alumnos de un aula cerrada", aux.post("/panel/marcar", {"dni": "00000005"})[1]["resultado"] == "NO_ENCONTRADO")
if PSQL:
    sql("UPDATE sesion_renovacion SET panel_ultimo = now() - interval '16 minutes' WHERE panel_aulas IS NOT NULL")
    yo = aux.get("/auth/me")[1]
    revisar("16 minutos sin uso: sigue cerrado al resto", yo["enPanel"] and aux.get("/alumnos")[0] == 403 and aux.get("/aulas")[0] == 403, yo)
    revisar("bloqueado no deja marcar", aux.post("/panel/marcar", {"dni": "00000001"})[0] == 403)
    revisar("no se reabre con otra contraseña", aux.post("/panel/abrir", {"aulaIds": [], "clave": "otra-clave-1"})[0] == 400)
    revisar("se reabre con la contraseña y las mismas aulas", aux.post("/panel/abrir", {"aulaIds": [], "clave": CLAVE})[0] == 204
            and [a["id"] for a in aux.get("/panel/estado")[1]["aulas"]] == [aula["Aula A"]])
    sql("UPDATE sesion_renovacion SET panel_ultimo = now() - interval '16 minutes' WHERE panel_aulas IS NOT NULL")
else:
    resultados["omitidas"] += 4
    print("  (omitido el bloqueo por tiempo: falta SIGA_PSQL)")
revisar("se cierra solo con la contraseña", aux.post("/panel/salir", {"clave": "otra-clave-1"})[0] == 400
        and aux.post("/panel/salir", {"clave": CLAVE})[0] == 204 and aux.get("/alumnos")[0] == 200)

# ---------- Mataderos ----------
print("\nMataderos y notas")
curso = (dire.get("/cursos")[1] or [None])[0]
curso = curso["id"] if curso else dire.post("/cursos", {"nombre": "Curso de prueba"})[1]["id"]
preguntas = [{"cursoId": curso, "correcta": "A", "puntos": 2, "penalidad": 0.5} for _ in range(5)]
mat = dire.post("/mataderos", {"fecha": str(hoy), "titulo": "Prueba", "aulaIds": [], "preguntas": preguntas})[1]["id"]
r = dire.put(f"/mataderos/{mat}/hojas", {"hojas": [{"alumnoId": ids["00000001"], "respuestas": "AAB-A", "version": 0}]})
revisar("nota = aciertos − penalidad", r[0] == 200 and r[1][0]["nota"] == 5.5, r)
dire.put(f"/mataderos/{mat}", {"fecha": str(hoy), "titulo": "Prueba", "aulaIds": [], "preguntas": [{**p, "correcta": "B"} for p in preguntas]})
nota = lambda: [a["nota"] for a in dire.get(f"/mataderos/{mat}")[1]["alumnos"] if a["alumnoId"] == ids["00000001"]][0]
revisar("al corregir la clave la nota se recalcula", nota() == 0.5, nota())
r = a_la_vez([lambda x=x: dire.put(f"/mataderos/{mat}/hojas", {"hojas": [{"alumnoId": ids["00000002"], "respuestas": x * 5, "version": 0}]}) for x in "ABCDE"])
revisar("si cinco editan la misma hoja, gana una y las demás reciben aviso", codigos(r) == {200: 1, 409: 4}, codigos(r))
filas = [["DNI"] + [f"P{n}" for n in range(1, 6)]] + [[d] + ["A"] * 5 for d in ("1", "3", "001234567", "1234567", "AB12345", "00000004", "77777777")]
filas[1][0], filas[2][0] = "000001", "000003"
r = dire.post(f"/mataderos/{mat}/revisar", {"filas": filas})[1]["filas"]
revisar("importar reconoce DNI y pasaporte, y rechaza los que no existen", [bool(x["alumnoId"]) for x in r] == [True, True, True, True, True, True, False],
        [(x["identificador"], x["errores"]) for x in r])
dire.post(f"/mataderos/{mat}/estado", {"estado": "CERRADO"})
portal = entrar("00000001", "00000001")
revisar("el alumno ve su nota y su puesto", portal.get("/portal/mataderos")[1][0]["nota"] == 0.5 and portal.get("/portal/ranking")[1]["yo"]["total"] == 2)
revisar("el alumno no entra al SIGA", portal.get("/alumnos")[0] == 403 and portal.get("/pagos")[0] == 403)

# ---------- Pagos ----------
print("\nPagos")
cargo = sec.post("/pagos/cargos", {"alumnoId": ids["00000001"], "concepto": "Material", "monto": 100, "vence": str(hoy)})[1]["id"]
r = a_la_vez([lambda: sec.post(f"/pagos/cargos/{cargo}/pagos", {"monto": 60, "medio": "Yape"}) for _ in range(8)])
revisar("ocho pagos de 60 a la vez sobre 100: entra uno", codigos(r)[400] == 7, codigos(r))
revisar("no acepta un vencimiento absurdo", sec.post("/pagos/cargos", {"alumnoId": ids["00000001"], "concepto": "x", "monto": 1, "vence": "+999999-12-12"})[0] == 400)

# ---------- Resistencia ----------
print("\nSeguridad y datos raros")
r = a_la_vez([lambda n=n: Cliente().post("/auth/login", {"login": "secretaria", "clave": f"mala-clave-{n}"}) for n in range(40)])
revisar("40 contraseñas a la vez: solo 5 se revisan", codigos(r) == {401: 5, 429: 35}, codigos(r))
revisar("una dirección IP larga no impide entrar", entrar("direccion", cabeceras={"X-Forwarded-For": "9" * 70}).estado == 200)
revisar("un token falso no entra", Cliente().pedir("GET", "/aulas", cabeceras={"Authorization": "Bearer a.b.c"})[0] == 401)
nulos = [("/roles", {"nombre": "x", "permisos": [None]}), ("/mataderos", {"fecha": str(hoy), "preguntas": [None]}),
         ("/horarios/clases", {**clase, "dias": [None]}), ("/importar/alumnos", {"filas": [None, None]})]
revisar("listas con huecos: error claro, no una caída", all(admin.post(p, c)[0] == 400 for p, c in nulos))
revisar("una foto con demasiada resolución se rechaza", subir_foto(sec, ids["00000001"], png(12000, 12000))[0] == 400)
revisar("una foto grande normal se acepta", subir_foto(sec, ids["00000001"], png(4000, 3000))[0] == 204)
for n in range(12):
    admin.post("/condiciones", {"nombre": f"Condición de prueba con nombre largo {n}"})
revisar("la plantilla de estudiantes sale aunque haya muchas condiciones", admin.get("/importar/alumnos/plantilla")[0] == 200)
sec.post("/horarios/sin-clases", {"fecha": ayer, "aulas": [aula["Aula B"]], "confirmarRegistros": True})
sec.delete(f"/horarios/sin-clases?aulaId={aula['Aula B']}&fecha={ayer}")
actividad = dire.get("/bitacora?entidad=sin_clases")[1]["filas"]
revisar("quitar un día sin clases queda anotado", [b["accion"] for b in actividad] == ["ELIMINAR", "CREAR"], actividad)

# ---------- Importación ----------
print("\nImportación masiva")
filas = [["DNI", "Nombres", "Apellidos", "Condición", "Aula"]] + [[str(60000000 + n), f"Nombre{n}", "Masivo", condicion, "Aula B"] for n in range(120)]
fin = {}


def importar():
    inicio = time.time()
    fin["r"] = sec.post("/importar/alumnos", {"filas": filas, "confirmar": True})
    fin["s"] = time.time() - inicio


hilo = threading.Thread(target=importar)
hilo.start()
espera = 0
while hilo.is_alive():
    inicio = time.time()
    entrar("direccion")
    espera = max(espera, time.time() - inicio)
hilo.join()
revisar("importa 120 estudiantes", fin["r"][0] == 200 and fin["r"][1]["creados"] == 120, fin["r"])
revisar("mientras tanto los demás entran sin quedarse esperando", espera < max(3, fin["s"] * 0.7), f"{espera:.1f} s de {fin['s']:.1f} s")
revisar("un alumno importado entra al portal", entrar("60000007", "60000007").estado == 200)

v = dire.get("/bitacora/verificar")[1]
revisar("el registro de actividad queda íntegro después de todo", v["integra"], v)

print(f"\n{resultados['bien']} bien, {resultados['mal']} mal, {resultados['omitidas']} omitidas")
sys.exit(1 if resultados["mal"] else 0)
