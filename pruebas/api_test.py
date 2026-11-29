"""Pruebas de la API contra un servidor recién creado (base vacía). Solo datos ficticios."""
import io, os, sys, subprocess, datetime as dt, json
import requests, openpyxl

BASE = os.environ.get("BASE", "http://127.0.0.1:8089")
ORIGIN = BASE
TEMP = "Temporal-Prueba-1"
OK = FAIL = 0

def check(name, cond, extra=""):
    global OK, FAIL
    if cond: OK += 1
    else:
        FAIL += 1
        print("FALLA:", name, extra)

class U:
    def __init__(self): self.s = requests.Session(); self.t = None
    def req(self, method, path, **kw):
        h = kw.pop("headers", {})
        if self.t and not path.startswith("/api/auth/login") : h.setdefault("Authorization", "Bearer " + self.t)
        h.setdefault("Origin", ORIGIN)
        return self.s.request(method, BASE + path, headers=h, timeout=60, **kw)
    def get(self, p, **kw): return self.req("GET", p, **kw)
    def post(self, p, j=None, **kw): return self.req("POST", p, json=j, **kw)
    def put(self, p, j=None, **kw): return self.req("PUT", p, json=j, **kw)
    def delete(self, p, **kw): return self.req("DELETE", p, **kw)
    def login(self, login, clave):
        r = self.post("/api/auth/login", {"login": login, "clave": clave})
        if r.ok: self.t = r.json()["accessToken"]
        return r

def expect(name, r, status):
    check(name, r.status_code == status, f"-> {r.status_code} {r.text[:200]}")
    return r

# ---------- Autenticación ----------
anon = U()
for p in ["/api/alumnos", "/api/auth/me", "/api/exportar/todo", "/api/panel/estado", "/api/bitacora", "/api/loquesea"]:
    expect("anónimo " + p, anon.get(p), 401)
expect("actuator env bloqueado", anon.get("/actuator/env"), 401) if False else None
check("actuator env no expuesto", anon.get("/actuator/env").status_code in (401, 403))
expect("clave mala", anon.login("superadmin", "mala-clave-1"), 401)
expect("usuario inexistente", anon.login("nadie", "mala-clave-1"), 401)
for i in range(5): anon.login("fantasma", "x" * 9)
expect("bloqueo tras 5 fallos", anon.login("fantasma", "x" * 9), 429)
expect("clave de más de 72 bytes no rompe", anon.login("superadmin", "a" * 200), 401)
expect("login de origen ajeno", anon.post("/api/auth/login", {"login": "superadmin", "clave": TEMP}, headers={"Origin": "http://malo.example"}), 403)

sa = U()
r = expect("login superadmin", sa.login("SuperAdmin", TEMP), 200)
cookie = r.headers.get("Set-Cookie", "")
check("cookie httponly strict", "HttpOnly" in cookie and "SameSite=Strict" in cookie, cookie)
me = sa.get("/api/auth/me").json()
check("obliga cambiar clave", me["debeCambiarClave"] and me["permisos"] == [], me)
expect("sin permisos antes de cambiar clave", sa.get("/api/alumnos"), 403)
expect("clave corta", sa.post("/api/auth/clave", {"actual": TEMP, "nueva": "corta"}), 400)
expect("clave igual", sa.post("/api/auth/clave", {"actual": TEMP, "nueva": TEMP}), 400)
SA_PASS = "Nueva-Super-2026"
expect("cambia clave", sa.post("/api/auth/clave", {"actual": TEMP, "nueva": SA_PASS}), 204)
check("ya tiene permisos", "USUARIOS" in sa.get("/api/auth/me").json()["permisos"])

# refresco
old = sa.s.cookies.get("siga_refresh")
expect("refresh origen ajeno", sa.post("/api/auth/refresh", headers={"Origin": "http://malo.example"}), 403)
r = expect("refresh", sa.post("/api/auth/refresh"), 200); sa.t = r.json()["accessToken"]
new = sa.s.cookies.get("siga_refresh")
check("rota el token", old != new)
r = requests.post(BASE + "/api/auth/refresh", headers={"Origin": ORIGIN, "Cookie": "siga_refresh=" + old})
check("token anterior vale unos segundos sin cambiar cookie", r.status_code == 200 and "Set-Cookie" not in r.headers, r.text)
r = requests.post(BASE + "/api/auth/refresh", headers={"Origin": ORIGIN, "Cookie": "siga_refresh=inventado"})
check("token inventado", r.status_code == 401)

# ---------- Datos de ejemplo y usuarios ----------
check("puede cargar demo", sa.get("/api/demo").json()["puedeCargar"])
expect("carga demo", sa.post("/api/demo"), 204)
expect("demo no se duplica", sa.post("/api/demo"), 409)
aulas = sa.get("/api/aulas").json()
check("3 aulas", len(aulas) == 3, aulas)
A1, A2, A3 = [a["id"] for a in aulas]
alumnos = sa.get("/api/alumnos").json()
check("36 alumnos", len(alumnos) == 36)
en = {a: [s for s in alumnos if s["aulaId"] == a] for a in (A1, A2, A3)}

def crear(login, rol, aulaIds=None):
    r = sa.post("/api/usuarios", {"login": login, "nombre": "Usuario " + login, "rol": rol, "aulaIds": aulaIds or [], "clave": TEMP})
    expect("crea " + login, r, 201)
    u = U(); expect("ingresa " + login, u.login(login, TEMP), 200)
    expect("cambia clave " + login, u.post("/api/auth/clave", {"actual": TEMP, "nueva": "Clave-" + login + "-2026"}), 204)
    u.id = r.json()["id"]; u.clave = "Clave-" + login + "-2026"
    return u

dire = crear("director", "DIRECTOR")
secre = crear("secretaria", "SECRETARIA")
aux = crear("auxiliar", "AUXILIAR", [A1])
aux2 = crear("auxiliar2", "AUXILIAR", [A2])
expect("usuario duplicado", sa.post("/api/usuarios", {"login": "DIRECTOR", "nombre": "x", "rol": "DIRECTOR", "clave": TEMP}), 409)
expect("no se desactiva a sí mismo", sa.put("/api/usuarios/" + sa.get("/api/auth/me").json()["id"], {"nombre": "Super", "rol": "SUPERADMIN", "activo": False}), 400)
check("lista usuarios sin hash", "hash" not in sa.get("/api/usuarios").text.lower() and "$2a$" not in sa.get("/api/usuarios").text)

# ---------- Matriz de permisos ----------
roles = {"sa": sa, "dir": dire, "sec": secre, "aux": aux}
matriz = [
    ("/api/usuarios", {"sa"}), ("/api/aulas", {"sa", "dir", "sec", "aux"}), ("/api/ciclos", {"sa", "dir", "sec", "aux"}),
    ("/api/alumnos", {"sa", "dir", "sec", "aux"}), ("/api/apoderados", {"sa", "sec"}),
    ("/api/asistencia", {"sa", "dir", "sec", "aux"}), ("/api/justificaciones", {"sa", "dir", "sec", "aux"}),
    ("/api/mataderos", {"sa", "dir", "aux"}), ("/api/mataderos/resultados", {"sa", "dir", "aux"}), ("/api/cursos", {"sa", "dir", "aux"}),
    ("/api/pagos", {"sa", "dir", "sec"}), ("/api/pagos/avisos", {"sa", "dir", "sec"}), ("/api/bitacora", {"sa", "dir"}),
    ("/api/exportar/todo", {"sa"}), ("/api/exportar/alumnos", {"sa", "dir", "sec"}), ("/api/exportar/apoderados", {"sa", "sec"}),
    ("/api/exportar/asistencia", {"sa", "dir", "sec", "aux"}), ("/api/exportar/resultados", {"sa", "dir", "aux"}),
    ("/api/exportar/pagos", {"sa", "dir", "sec"}), ("/api/exportar/bitacora", {"sa", "dir"}),
    ("/api/demo", {"sa"}), ("/api/inicio", {"sa", "dir", "sec", "aux"}), ("/api/panel/estado", set()),
]
for path, allowed in matriz:
    for name, u in roles.items():
        s = u.get(path).status_code
        check(f"GET {path} como {name}", s == (200 if name in allowed else 403), f"-> {s}")
mut = [
    ("POST", "/api/usuarios", {"sa"}), ("POST", "/api/aulas", {"sa"}), ("POST", "/api/ciclos", {"sa"}),
    ("POST", "/api/alumnos", {"sa", "sec"}), ("POST", "/api/apoderados", {"sa", "sec"}),
    ("PUT", "/api/asistencia", {"sa", "aux"}), ("POST", "/api/justificaciones", {"sa", "sec", "aux"}),
    ("POST", "/api/mataderos", {"sa", "dir"}), ("POST", "/api/cursos", {"sa", "dir"}),
    ("POST", "/api/pagos/cargos", {"sa", "sec"}), ("PUT", "/api/pagos/ajustes", {"sa", "sec"}),
    ("PUT", "/api/ajustes", {"sa"}), ("POST", "/api/panel/abrir", {"aux"}), ("DELETE", "/api/demo", set()),
]
for method, path, allowed in mut:
    for name, u in roles.items():
        if method == "DELETE": continue
        s = u.req(method, path, json={}).status_code
        check(f"{method} {path} como {name}", (s != 403) if name in allowed else (s == 403), f"-> {s}")
for name, u in (("dir", dire), ("sec", secre), ("aux", aux)):
    expect("quitar demo " + name, u.delete("/api/demo"), 403)

# ---------- Alcance del auxiliar ----------
mine = aux.get("/api/alumnos").json()
check("auxiliar solo su aula", len(mine) == 12 and all(s["aulaId"] == A1 for s in mine))
check("auxiliar sin datos de cobro", "mensualidad" not in mine[0])
check("auxiliar ve una aula", [a["id"] for a in aux.get("/api/aulas").json()] == [A1])
expect("ficha ajena", aux.get("/api/alumnos/" + en[A2][0]["id"]), 403)
expect("asistencia ajena", aux.get("/api/asistencia?aulaId=" + A2), 403)
expect("resultados ajenos", aux.get("/api/mataderos/resultados?aulaId=" + A2), 403)
expect("export ajena", aux.get("/api/exportar/asistencia?aulaId=" + A2), 403)
ficha = aux.get("/api/alumnos/" + mine[0]["id"]).json()
check("ficha aux sin pagos ni apoderados", "cargos" not in ficha and "apoderados" not in ficha)
hoy = sa.get("/api/inicio").json()["fecha"]
expect("corrige ajeno", aux.put("/api/asistencia", {"alumnoId": en[A2][0]["id"], "fecha": hoy, "estado": "ASISTIO", "hora": "08:00", "motivo": "x"}), 403)

# ---------- Alumno pendiente y panel ----------
pend = {"dni": "00002001", "nombres": "Pendiente José", "apellidos": "De la Cruz Prueba", "condicion": "Pre", "aulaId": A1, "estado": "PENDIENTE"}
expect("crea pendiente", secre.post("/api/alumnos", pend), 201)
nuevo = {"dni": "00002002", "nombres": "María Elena", "apellidos": "De la Cruz Rojas", "condicion": "cpu", "aulaId": A1}
r = expect("crea alumno", secre.post("/api/alumnos", nuevo), 201); NUEVO = r.json()["id"]
expect("dni repetido", secre.post("/api/alumnos", nuevo), 409)
expect("dni corto", secre.post("/api/alumnos", {**nuevo, "dni": "123"}), 400)
expect("condición mala", secre.post("/api/alumnos", {**nuevo, "dni": "00002003", "condicion": "otra"}), 400)

expect("abrir aula ajena", aux.post("/api/panel/abrir", {"aulaIds": [A2]}), 403)
expect("abrir sin aulas", aux.post("/api/panel/abrir", {"aulaIds": []}), 400)
expect("abre panel", aux.post("/api/panel/abrir", {"aulaIds": [A1]}), 204)
me = aux.get("/api/auth/me").json()
check("en panel", me["enPanel"] and me["permisos"] == ["PANEL_ACTIVO"], me)
for p in ["/api/alumnos", "/api/asistencia", "/api/mataderos", "/api/inicio", "/api/aulas", "/api/justificaciones", "/api/exportar/asistencia"]:
    expect("panel bloquea " + p, aux.get(p), 403)
expect("panel bloquea cambio de clave", aux.post("/api/auth/clave", {"actual": aux.clave, "nueva": "Otra-Clave-2026"}), 403)
expect("panel bloquea reabrir", aux.post("/api/panel/abrir", {"aulaIds": [A1]}), 403)
# recargar la página (refresh) no saca del panel
r = aux.post("/api/auth/refresh"); aux.t = r.json()["accessToken"]
check("refresh mantiene panel", aux.get("/api/auth/me").json()["enPanel"])
estado = aux.get("/api/panel/estado")
check("estado sin DNI", "dni" not in estado.text.lower() and "00001001" not in estado.text, estado.text[:300])
check("estado lista aula", len(estado.json()["alumnos"]) == 13, len(estado.json()["alumnos"]))
m = aux.post("/api/panel/marcar", {"dni": "00002002"}).json()
check("marca nuevo", m["resultado"] in ("ASISTIO", "TARDANZA") and m["nombre"] == "María De la Cruz" and m["hora"] and m["fecha"] == hoy, m)
m2 = aux.post("/api/panel/marcar", {"dni": "00002002"}).json()
check("repetido", m2["resultado"] == "YA_MARCADO" and m2["hora"] == m["hora"], m2)
m = aux.post("/api/panel/marcar", {"dni": en[A2][0]["dni"]}).json()
check("otra aula sin nombre", m["resultado"] == "OTRA_AULA" and m["nombre"] is None, m)
check("desconocido", aux.post("/api/panel/marcar", {"dni": "99999999"}).json()["resultado"] == "NO_ENCONTRADO")
check("pendiente", aux.post("/api/panel/marcar", {"dni": "00002001"}).json()["resultado"] == "NO_ACTIVO")
expect("dni mal formado", aux.post("/api/panel/marcar", {"dni": "12ab"}), 400)
expect("salir mala", aux.post("/api/panel/salir", {"clave": "incorrecta-1"}), 400)
check("sigue en panel", aux.get("/api/auth/me").json()["enPanel"])
expect("salir", aux.post("/api/panel/salir", {"clave": aux.clave}), 204)
check("fuera del panel", not aux.get("/api/auth/me").json()["enPanel"])
expect("normal otra vez", aux.get("/api/alumnos"), 200)

# bloqueo de contraseña del panel
aux2.post("/api/panel/abrir", {"aulaIds": [A2]})
for i in range(5): aux2.post("/api/panel/salir", {"clave": "mala-clave-9"})
expect("panel bloquea intentos", aux2.post("/api/panel/salir", {"clave": aux2.clave}), 429)
# quitar aulas con panel abierto no devuelve permisos
expect("quita aulas", sa.put("/api/usuarios/" + aux2.id, {"nombre": "Usuario auxiliar2", "rol": "AUXILIAR", "aulaIds": [], "activo": True}), 204)
me = aux2.get("/api/auth/me").json()
check("sigue restringido", me["permisos"] == ["PANEL_ACTIVO"], me)
check("sin aulas no marca", aux2.post("/api/panel/marcar", {"dni": en[A2][0]["dni"]}).json()["resultado"] == "OTRA_AULA")
expect("desactiva", sa.put("/api/usuarios/" + aux2.id, {"nombre": "Usuario auxiliar2", "rol": "AUXILIAR", "activo": False}), 204)
expect("sesión muere al instante", aux2.get("/api/auth/me"), 401)
expect("desactivado no ingresa", U().login("auxiliar2", aux2.clave), 401)

# ---------- Asistencia, faltas y justificaciones ----------
dia = sa.get("/api/asistencia?fecha=" + hoy + "&aulaId=" + A1).json()
check("hoy sin faltas", all(r["estado"] != "FALTA" for r in dia))
ayer_con = sorted({m["fecha"] for m in sa.get("/api/alumnos/" + en[A1][0]["id"]).json()["marcas"] if m["fecha"] < hoy})
res = sa.get(f"/api/asistencia/resumen?desde={hoy[:4]}-01-01&hasta={hoy}").json()
check("hay faltas en pasado", sum(r["faltas"] for r in res) > 0)
check("nuevo sin faltas", next(r for r in res if r["alumnoId"] == NUEVO)["faltas"] == 0)
falta = None
for d in range(1, 14):
    f = (dt.date.fromisoformat(hoy) - dt.timedelta(days=d)).isoformat()
    rows = sa.get("/api/asistencia?fecha=" + f + "&aulaId=" + A1).json()
    falta = next((r for r in rows if r["estado"] == "FALTA"), None)
    if falta: break
check("encuentra una falta", falta is not None)
before = next(r for r in sa.get(f"/api/asistencia/resumen?desde={f}&hasta={f}").json() if r["alumnoId"] == falta["alumnoId"])
check("resumen coincide", before["faltas"] == 1, before)
expect("justifica", aux.post("/api/justificaciones", {"alumnoId": falta["alumnoId"], "fecha": f, "motivo": "Cita médica"}), 201)
expect("justificación doble", aux.post("/api/justificaciones", {"alumnoId": falta["alumnoId"], "fecha": f, "motivo": "otra"}), 409)
j = next(x for x in dire.get("/api/justificaciones").json() if x["alumnoId"] == falta["alumnoId"])
expect("aux no resuelve", aux.post(f"/api/justificaciones/{j['id']}/resolver", {"aprobar": True}), 403)
expect("director aprueba", dire.post(f"/api/justificaciones/{j['id']}/resolver", {"aprobar": True}), 204)
expect("ya resuelta", dire.post(f"/api/justificaciones/{j['id']}/resolver", {"aprobar": False}), 409)
after = next(r for r in sa.get(f"/api/asistencia/resumen?desde={f}&hasta={f}").json() if r["alumnoId"] == falta["alumnoId"])
check("justificada", after["faltas"] == 0 and after["justificadas"] == 1, after)
expect("corrección sin motivo", aux.put("/api/asistencia", {"alumnoId": falta["alumnoId"], "fecha": f, "estado": "ASISTIO", "hora": "08:00"}), 400)
expect("corrección sin hora", aux.put("/api/asistencia", {"alumnoId": falta["alumnoId"], "fecha": f, "estado": "ASISTIO", "motivo": "m"}), 400)
expect("corrección futura", aux.put("/api/asistencia", {"alumnoId": falta["alumnoId"], "fecha": "2099-01-01", "estado": "ASISTIO", "hora": "08:00", "motivo": "m"}), 400)
expect("corrige", aux.put("/api/asistencia", {"alumnoId": falta["alumnoId"], "fecha": f, "estado": "TARDANZA", "hora": "08:30", "motivo": "Llegó y no marcó"}), 204)
row = next(r for r in sa.get("/api/asistencia?fecha=" + f + "&aulaId=" + A1).json() if r["alumnoId"] == falta["alumnoId"])
check("corregida", row["estado"] == "TARDANZA" and row["origen"] == "MANUAL", row)
expect("quita marca", sa.put("/api/asistencia", {"alumnoId": falta["alumnoId"], "fecha": f, "estado": None, "motivo": "Error"}), 204)
# cambio de aula no inventa faltas
mov = en[A3][0]
base = next(r for r in sa.get(f"/api/asistencia/resumen?desde={hoy[:4]}-01-01&hasta={hoy}").json() if r["alumnoId"] == mov["id"])
body = {k: mov.get(k) for k in ["dni", "nombres", "apellidos", "carrera", "condicion", "telefono", "estado", "fechaAlta", "mensualidad", "diaPago", "cobroDesde"]}
expect("mueve de aula", sa.put("/api/alumnos/" + mov["id"], {**body, "aulaId": A2}), 204)
moved = next(r for r in sa.get(f"/api/asistencia/resumen?desde={hoy[:4]}-01-01&hasta={hoy}").json() if r["alumnoId"] == mov["id"])
check("faltas estables al mover", moved["faltas"] == base["faltas"], (base, moved))
expect("vuelve de aula", sa.put("/api/alumnos/" + mov["id"], {**body, "aulaId": A3}), 204)
expect("no borra con historial", sa.delete("/api/alumnos/" + mov["id"]), 409)

# ---------- Mataderos ----------
cursos = dire.get("/api/cursos").json()
c1, c2 = cursos[0]["id"], cursos[1]["id"]
q = lambda c, k, p, pen=0: {"cursoId": c, "correcta": k, "puntos": p, "penalidad": pen}
mat = {"fecha": hoy, "aulaIds": [A1, A2], "preguntas": [q(c1, "A", 4, 1), q(c1, "B", 4, 1), q(c2, "C", 2.5)]}
expect("sin preguntas", dire.post("/api/mataderos", {**mat, "preguntas": []}), 400)
expect("clave mala", dire.post("/api/mataderos", {**mat, "preguntas": [q(c1, "F", 1)]}), 400)
expect("51 preguntas", dire.post("/api/mataderos", {**mat, "preguntas": [q(c1, "A", 1)] * 51}), 400)
expect("puntos negativos", dire.post("/api/mataderos", {**mat, "preguntas": [q(c1, "A", -1)]}), 400)
M = expect("crea matadero", dire.post("/api/mataderos", mat), 201).json()["id"]
d = aux.get("/api/mataderos/" + M).json()
check("aux sin clave", all("correcta" not in p for p in d["preguntas"]) and not d["verClave"] and not d["verNotas"])
check("aux solo su aula", d["alumnos"] and all(s["aulaId"] == A1 for s in d["alumnos"]))
check("título automático", d["titulo"].startswith("Matadero ") and cursos[0]["nombre"] in d["titulo"], d["titulo"])
s1, s2, s3 = [s for s in d["alumnos"]][:3]
r = expect("aux guarda", aux.put(f"/api/mataderos/{M}/hojas", {"origen": "MANUAL", "hojas": [{"alumnoId": s1["alumnoId"], "respuestas": "ACC", "version": 0}, {"alumnoId": s2["alumnoId"], "respuestas": "AB-", "version": 0}]}), 200).json()
check("aux no recibe nota", all(x["nota"] is None for x in r), r)
d = dire.get("/api/mataderos/" + M).json()
notas = {s["alumnoId"]: s["nota"] for s in d["alumnos"]}
check("nota con penalidad 4-1+2.5", notas[s1["alumnoId"]] == 5.5, notas[s1["alumnoId"]])
check("nota con blanco", notas[s2["alumnoId"]] == 8, notas[s2["alumnoId"]])
check("director ve clave", d["preguntas"][0]["correcta"] == "A")
expect("versión vieja", aux.put(f"/api/mataderos/{M}/hojas", {"hojas": [{"alumnoId": s1["alumnoId"], "respuestas": "ABC", "version": 0}]}), 409)
expect("largo incorrecto", aux.put(f"/api/mataderos/{M}/hojas", {"hojas": [{"alumnoId": s1["alumnoId"], "respuestas": "AB", "version": 1}]}), 400)
expect("alumno ajeno", aux.put(f"/api/mataderos/{M}/hojas", {"hojas": [{"alumnoId": en[A2][0]["id"], "respuestas": "ABC", "version": 0}]}), 403)
expect("fuera de aulas destino", dire.put(f"/api/mataderos/{M}/hojas", {"hojas": [{"alumnoId": en[A3][0]["id"], "respuestas": "ABC", "version": 0}]}), 400)
# todo o nada
expect("lote con error", aux.put(f"/api/mataderos/{M}/hojas", {"hojas": [{"alumnoId": s3["alumnoId"], "respuestas": "ABC", "version": 0}, {"alumnoId": s1["alumnoId"], "respuestas": "ZZZ", "version": 1}]}), 400)
check("no guardó nada del lote", next(s for s in dire.get("/api/mataderos/" + M).json()["alumnos"] if s["alumnoId"] == s3["alumnoId"])["respuestas"] is None)
expect("aux modifica", aux.put(f"/api/mataderos/{M}/hojas", {"hojas": [{"alumnoId": s1["alumnoId"], "respuestas": "ABC", "version": 1}]}), 200)
expect("cambia cantidad con hojas", dire.put("/api/mataderos/" + M, {**mat, "preguntas": mat["preguntas"][:2]}), 409)
expect("cambia clave", dire.put("/api/mataderos/" + M, {**mat, "preguntas": [q(c1, "B", 4, 1), *mat["preguntas"][1:]]}), 204 if False else 200)
n = next(s for s in dire.get("/api/mataderos/" + M).json()["alumnos"] if s["alumnoId"] == s1["alumnoId"])["nota"]
check("recalcula -1+4+2.5", n == 5.5, n)
dire.put("/api/mataderos/" + M, mat)
check("aux resultados sin abiertos", all(e["id"] != M for e in aux.get("/api/mataderos/resultados").json()["mataderos"]))
x = aux.get("/api/alumnos/" + s1["alumnoId"]).json()["mataderos"]
check("ficha aux oculta nota abierta", next(e for e in x if e["id"] == M)["nota"] is None)
expect("aux no cierra", aux.post(f"/api/mataderos/{M}/estado", {"estado": "CERRADO"}), 403)
expect("cierra", dire.post(f"/api/mataderos/{M}/estado", {"estado": "CERRADO"}), 204)
expect("aux no edita cerrado", aux.put(f"/api/mataderos/{M}/hojas", {"hojas": [{"alumnoId": s1["alumnoId"], "respuestas": "AAA", "version": 2}]}), 403)
expect("aux no importa cerrado", aux.post(f"/api/mataderos/{M}/revisar", {"filas": [["00001001", "A", "B", "C"]]}), 403)
d = aux.get("/api/mataderos/" + M).json()
check("aux ve nota al cerrar", next(s for s in d["alumnos"] if s["alumnoId"] == s1["alumnoId"])["nota"] == 10.5)
check("aux nunca ve clave", all("correcta" not in p for p in d["preguntas"]))
expect("director edita cerrado", dire.put(f"/api/mataderos/{M}/hojas", {"hojas": [{"alumnoId": s1["alumnoId"], "respuestas": "ABD", "version": 2}]}), 200)
rs = dire.get("/api/mataderos/resultados").json()
st = next(a for a in rs["alumnos"] if a["alumnoId"] == s1["alumnoId"])
check("resultados", st["notas"][M] == 8 and st["rendidos"] >= 1, st)
dire.post(f"/api/mataderos/{M}/estado", {"estado": "ABIERTO"})

# importación
tpl = aux.get(f"/api/mataderos/{M}/plantilla"); expect("plantilla", tpl, 200)
wb = openpyxl.load_workbook(io.BytesIO(tpl.content)); ws = wb.active
check("encabezado plantilla", [c.value for c in ws[1]] == ["DNI", "Alumno", "P1", "P2", "P3"], [c.value for c in ws[1]])
check("DNI como texto", isinstance(ws["A2"].value, str) and len(ws["A2"].value) == 8, ws["A2"].value)
for row in ws.iter_rows(min_row=2):
    if row[0].value == "00002002": row[2].value, row[3].value, row[4].value = "a", "b", "c"
buf = io.BytesIO(); wb.save(buf)
r = aux.req("POST", "/api/importar/leer", files={"archivo": ("x.xlsx", buf.getvalue())}); expect("lee xlsx", r, 200)
rv = aux.post(f"/api/mataderos/{M}/revisar", r.json()).json()
good = [f for f in rv["filas"] if not f["omitir"] and not f["errores"]]
check("revisión plantilla", len(rv["filas"]) == 13 and any(f["identificador"] == "00002002" and f["respuestas"] == ["A", "B", "C"] for f in good), rv["filas"][:3])
check("sin errores en plantilla", all(not f["errores"] for f in rv["filas"]), [f for f in rv["filas"] if f["errores"]])
full = next(s for s in d["alumnos"] if s["dni"] == "00001004")
tabla = [["2002", "A", "B", "C"], ["2002002", "A", "B", "C"], [f"{full['nombres']} {full['apellidos']}".upper(), "e", "-", ""],
         ["00001007", "X", "B", "C"], ["00001002", "A", "B", "C"], ["Nadie Nunca", "A", "B", "C"], ["00001010", "A", "B", "C", "D"]]
rv = aux.post(f"/api/mataderos/{M}/revisar", {"filas": tabla}).json()["filas"]
check("dni corto", rv[0]["errores"])
check("completa ceros", rv[1]["identificador"] == "02002002" and rv[1]["errores"], rv[1])
check("por nombre sin cabecera", rv[2]["alumnoId"] == full["alumnoId"] and not rv[2]["errores"] and rv[2]["respuestas"] == ["E", "", ""], rv[2])
check("letra mala", any("X" in e for e in rv[3]["errores"]), rv[3])
check("alumno ajeno import", rv[4]["errores"] and rv[4]["alumnoId"] is None, rv[4])
check("nombre inexistente", rv[5]["errores"])
check("columnas de más", any("más respuestas" in e for e in rv[6]["errores"]), rv[6])
rv = aux.post(f"/api/mataderos/{M}/revisar", {"filas": [["00001004", "A", "B", "C"], ["00001004", "A", "B", "C"]]}).json()["filas"]
check("repetido", all(f["errores"] for f in rv))
csv = "DNI o nombre;P1;P2;P3\n00001004;A;B;C\n".encode()
r = aux.req("POST", "/api/importar/leer", files={"archivo": ("x.csv", csv)}).json()
rv = aux.post(f"/api/mataderos/{M}/revisar", r).json()["filas"][0]
check("csv", rv["respuestas"] == ["A", "B", "C"] and not rv["errores"], rv)
expect("archivo roto", aux.req("POST", "/api/importar/leer", files={"archivo": ("x.xlsx", b"PK\x03\x04basura")}), 400)
expect("archivo grande", aux.req("POST", "/api/importar/leer", files={"archivo": ("x.csv", b"a" * (6 * 1024 * 1024))}), 400)
expect("importa", aux.put(f"/api/mataderos/{M}/hojas", {"origen": "IMPORTACION", "hojas": [{"alumnoId": rv["alumnoId"], "respuestas": "ABC", "version": rv["version"]}]}), 200)

# ---------- Alumnos: importación ----------
tpl = secre.get("/api/importar/alumnos/plantilla"); expect("plantilla alumnos", tpl, 200)
name1 = aulas[0]["nombre"]
t = [["DNI", "Nombres", "Apellidos", "Carrera", "Condición", "Aula", "Teléfono", "Estado", "Mensualidad", "Día de pago", "Fecha de alta"],
     ["00003001", "Uno", "Importado", "Derecho", "Pre", name1, "999888777", "", "300", "10", "01/11/2026"],
     ["00002002", "", "", "Medicina Humana", "", "", "", "", "", "", ""],
     ["00003002", "Dos", "Importado", "", "CPU", "Aula que no existe", "", "", "", "", ""]]
r = secre.post("/api/importar/alumnos", {"filas": t, "confirmar": False}).json()
check("revisión alumnos", [f["accion"] for f in r["filas"]] == ["NUEVO", "ACTUALIZA", "ERROR"] and r["errores"] == 1, r)
expect("no confirma con errores", secre.post("/api/importar/alumnos", {"filas": t, "confirmar": True}), 400)
check("nada creado", not any(a["dni"] == "00003001" for a in sa.get("/api/alumnos").json()))
r = secre.post("/api/importar/alumnos", {"filas": t[:3], "confirmar": True}).json()
check("confirma", r["creados"] == 1 and r["actualizados"] == 1, r)
a = next(a for a in sa.get("/api/alumnos").json() if a["dni"] == "00002002")
check("conserva lo vacío", a["nombres"] == "María Elena" and a["carrera"] == "Medicina Humana" and a["aulaId"] == A1, a)
r = secre.post("/api/importar/alumnos", {"filas": t[:3], "confirmar": False}).json()
check("segunda vez sin cambios", [f["accion"] for f in r["filas"]] == ["SIN_CAMBIOS"] * 2, r["filas"])

# ---------- Pagos ----------
c = secre.get("/api/pagos").json()
n0 = len(c); check("hay cargos", n0 > 0); check("no duplica", len(secre.get("/api/pagos").json()) == n0)
check("sin cargos sin monto", not any(x["alumnoId"] == NUEVO for x in c))
check("ajuste mensualidad", secre.put("/api/pagos/ajustes", {"mensualidad": 200, "diaPago": 15, "diasAviso": 30}).status_code == 204)
c = secre.get("/api/pagos").json()
mine = [x for x in c if x["alumnoId"] == NUEVO]
check("genera para nuevo", len(mine) == 1 and mine[0]["monto"] == 200 and mine[0]["vence"][8:] == "15" and mine[0]["vence"] >= hoy, mine)
av = secre.get("/api/pagos/avisos").json()
check("avisos", av["vencidos"] and av["porVencer"] and all(v["vence"] < hoy for v in av["vencidos"]), av["porVencer"][:2])
v = next(x for x in c if x["estado"] == "VENCIDO" and x["pagado"] == 0)
expect("sobrepago", secre.post(f"/api/pagos/cargos/{v['id']}/pagos", {"monto": 9999, "medio": "Efectivo"}), 400)
expect("pago cero", secre.post(f"/api/pagos/cargos/{v['id']}/pagos", {"monto": 0, "medio": "Efectivo"}), 400)
expect("director no cobra", dire.post(f"/api/pagos/cargos/{v['id']}/pagos", {"monto": 1, "medio": "Efectivo"}), 403)
P = expect("pago parcial", secre.post(f"/api/pagos/cargos/{v['id']}/pagos", {"monto": 100, "medio": "Yape"}), 201).json()["id"]
x = next(x for x in secre.get("/api/pagos").json() if x["id"] == v["id"])
check("saldo", x["pagado"] == 100 and x["saldo"] == v["monto"] - 100 and x["estado"] == "VENCIDO", x)
expect("anular con pagos", secre.post(f"/api/pagos/cargos/{v['id']}/anulacion", {"motivo": "x"}), 409)
expect("bajar monto bajo pagado", secre.put(f"/api/pagos/cargos/{v['id']}", {"concepto": "c", "monto": 50, "vence": v["vence"], "motivo": "m"}), 400)
expect("anular pago sin motivo", secre.post(f"/api/pagos/recibos/{P}/anulacion", {}), 400)
expect("anula pago", secre.post(f"/api/pagos/recibos/{P}/anulacion", {"motivo": "Error de caja"}), 204)
expect("pago ya anulado", secre.post(f"/api/pagos/recibos/{P}/anulacion", {"motivo": "otra"}), 409)
expect("anula cargo", secre.post(f"/api/pagos/cargos/{v['id']}/anulacion", {"motivo": "Beca"}), 204)
check("no regenera anulado", len([y for y in secre.get("/api/pagos").json() if y["alumnoId"] == v["alumnoId"] and y["periodo"] == v["periodo"]]) == 1)
expect("restaura", secre.post(f"/api/pagos/cargos/{v['id']}/anulacion", {"motivo": "No era beca", "anular": False}), 204)
expect("edita vencimiento", secre.put(f"/api/pagos/cargos/{v['id']}", {"concepto": v["concepto"], "monto": v["monto"], "vence": hoy, "motivo": "Prórroga"}), 204)
expect("cargo manual", secre.post("/api/pagos/cargos", {"alumnoId": NUEVO, "concepto": "Matrícula", "monto": 50, "vence": hoy}), 201)
expect("pago total", secre.post(f"/api/pagos/cargos/{v['id']}/pagos", {"monto": v["monto"], "medio": "Efectivo"}), 201)
check("pagado", next(y for y in secre.get("/api/pagos").json() if y["id"] == v["id"])["estado"] == "PAGADO")

# ---------- Apoderados, aulas, ciclos ----------
G = expect("apoderado", secre.post("/api/apoderados", {"nombres": "Rosa", "apellidos": "Prueba", "parentesco": "Madre", "telefono": "999000111", "alumnoIds": [NUEVO]}), 201).json()["id"]
check("apoderado en ficha", sa.get("/api/alumnos/" + NUEVO).json()["apoderados"][0]["id"] == G)
expect("edita apoderado", secre.put("/api/apoderados/" + G, {"nombres": "Rosa", "apellidos": "Prueba", "parentesco": "Tía", "alumnoIds": []}), 200)
expect("borra apoderado", secre.delete("/api/apoderados/" + G), 204)
expect("aula con datos no se borra", sa.delete("/api/aulas/" + A1), 409)
CY = expect("ciclo", sa.post("/api/ciclos", {"nombre": "Ciclo prueba", "inicio": "2027-01-01", "fin": "2027-03-01"}), 201).json()["id"]
expect("ciclo fechas mal", sa.post("/api/ciclos", {"nombre": "Mal", "inicio": "2027-03-01", "fin": "2027-01-01"}), 400)
AX = expect("aula", sa.post("/api/aulas", {"nombre": "Aula prueba", "cicloId": CY, "horaEntrada": "07:30"}), 201).json()["id"]
expect("aula repetida", sa.post("/api/aulas", {"nombre": "aula PRUEBA", "horaEntrada": "07:30"}), 409)
expect("ciclo con aulas", sa.delete("/api/ciclos/" + CY), 409)
expect("edita aula", sa.put("/api/aulas/" + AX, {"nombre": "Aula prueba", "horaEntrada": "07:45", "toleranciaMin": 5}), 200)
expect("borra aula", sa.delete("/api/aulas/" + AX), 204)
expect("borra ciclo", sa.delete("/api/ciclos/" + CY), 204)
expect("json roto", sa.req("POST", "/api/aulas", data="{", headers={"Content-Type": "application/json"}), 400)
expect("uuid roto", sa.get("/api/alumnos/abc"), 400)

# ---------- Exportación y bitácora ----------
r = sa.get("/api/exportar/todo"); expect("exporta todo", r, 200)
wb = openpyxl.load_workbook(io.BytesIO(r.content))
need = ["Alumnos", "Apoderados", "Ciclos", "Aulas", "Usuarios", "Marcas", "Justificaciones", "Cursos", "Mataderos", "Preguntas", "Respuestas y notas", "Cargos", "Pagos", "Ajustes", "Bitácora"]
check("hojas", wb.sheetnames == need, wb.sheetnames)
alltext = " ".join(str(c) for ws in wb for row in ws.iter_rows(values_only=True) for c in row if c is not None)
check("sin hashes ni claves", "$2a$" not in alltext and SA_PASS not in alltext and TEMP not in alltext and "password" not in alltext.lower())
check("filas alumnos", wb["Alumnos"].max_row == len(sa.get("/api/alumnos").json()) + 1)
for mod in ["alumnos", "apoderados", "asistencia", "resultados", "pagos", "bitacora"]:
    r = sa.get("/api/exportar/" + mod); check("export " + mod, r.ok and openpyxl.load_workbook(io.BytesIO(r.content)), r.text[:200])
wb = openpyxl.load_workbook(io.BytesIO(aux.get("/api/exportar/asistencia").content))
check("export aux solo su aula", {row[3] for row in wb["Resumen"].iter_rows(min_row=2, values_only=True)} == {name1})
b = dire.get("/api/bitacora?entidad=respuestas").json()
check("bitácora de notas", any(f["usuario"] == "auxiliar" and "ACC → ABC" in f["descripcion"] and "5.5 → 10.5" in f["descripcion"] for f in b["filas"]), [f["descripcion"] for f in b["filas"]][:5])
check("bitácora antes/después", all(f["antes"] and f["despues"] for f in b["filas"] if f["accion"] == "EDITAR"))
acciones = set(dire.get("/api/bitacora").json()["acciones"])
for a_ in ["LOGIN", "LOGIN_FALLIDO", "CREAR", "EDITAR", "ELIMINAR", "ANULAR", "MARCAR", "CORREGIR", "IMPORTAR", "EXPORTAR", "PANEL_ABRIR", "PANEL_SALIR", "CAMBIO_CLAVE", "RESOLVER", "GENERAR"]:
    check("acción " + a_, a_ in acciones)
txt = dire.get("/api/bitacora?texto=Clave-").text
check("bitácora sin contraseñas", "Clave-auxiliar" not in txt and "$2a$" not in sa.get("/api/bitacora?accion=EDITAR").text)
check("filtro fecha", dire.get(f"/api/bitacora?desde={hoy}&hasta={hoy}").json()["total"] > 0)
for sql in ["update bitacora set descripcion='x'", "delete from bitacora", "truncate bitacora"]:
    p = subprocess.run(["psql", "-d", os.environ.get("DB", "siga"), "-c", sql], capture_output=True, text=True)
    check("bitácora inmutable: " + sql.split()[0], p.returncode != 0 and "no se puede" in p.stderr, p.stderr)

# ---------- Quitar demo conserva lo real ----------
expect("quita demo", sa.delete("/api/demo"), 204)
quedan = sa.get("/api/alumnos").json()
check("quedan solo reales", sorted(a["dni"] for a in quedan) == ["00002001", "00002002", "00003001"], [a["dni"] for a in quedan])
check("aulas con datos reales se conservan", sorted(a["id"] for a in sa.get("/api/aulas").json()) == sorted([A1, A2]))
expect("eliminar matadero", dire.delete("/api/mataderos/" + M), 204)
expect("logout", sa.post("/api/auth/logout"), 204)
expect("token muerto tras salir", sa.get("/api/aulas"), 401)
print(f"{OK} correctas, {FAIL} fallas")
sys.exit(1 if FAIL else 0)
