package pe.academiafuturo.siga.common;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import pe.academiafuturo.siga.security.Actual;
import pe.academiafuturo.siga.security.UsuarioActual;
import tools.jackson.databind.ObjectMapper;

/** Bitácora: solo se agregan filas; la base de datos impide modificarlas. */
@Component
public class Auditoria {
    private final Db db;
    private final ObjectMapper json;

    public Auditoria(Db db, ObjectMapper json) {
        this.db = db;
        this.json = json;
    }

    public void registrar(String accion, String entidad, Object entidadId, String descripcion) {
        registrar(accion, entidad, entidadId, descripcion, null, null);
    }

    public void registrar(String accion, String entidad, Object entidadId, String descripcion,
                          Object antes, Object despues) {
        UsuarioActual user = Actual.opcional().orElse(null);
        insertar(user == null ? null : user.id(), user == null ? "sistema" : user.login(),
                user == null ? null : user.rol(), accion, entidad, entidadId, descripcion, antes, despues);
    }

    /** Para eventos sin sesión autenticada (intentos de ingreso). */
    public void registrarComo(java.util.UUID usuarioId, String usuario, String rol, String accion,
                              String entidad, Object entidadId, String descripcion) {
        insertar(usuarioId, usuario, rol, accion, entidad, entidadId, descripcion, null, null);
    }

    private void insertar(java.util.UUID usuarioId, String usuario, String rol, String accion, String entidad,
                          Object entidadId, String descripcion, Object antes, Object despues) {
        db.run("""
                INSERT INTO bitacora (fecha, usuario_id, usuario, rol, accion, entidad, entidad_id, descripcion, antes, despues, ip)
                VALUES (now(), CAST(:uid AS uuid), :usuario, :rol, :accion, :entidad, :eid, :descripcion,
                        CAST(:antes AS jsonb), CAST(:despues AS jsonb), :ip)
                """,
                Db.p("uid", usuarioId == null ? null : usuarioId.toString(),
                        "usuario", recortar(usuario, 254), "rol", rol == null ? null : recortar(rol, 60), "accion", accion, "entidad", entidad,
                        "eid", entidadId == null ? null : recortar(entidadId.toString(), 80),
                        "descripcion", recortar(descripcion, 600),
                        "antes", antes == null ? null : json.writeValueAsString(antes),
                        "despues", despues == null ? null : json.writeValueAsString(despues),
                        "ip", ip()));
    }

    private static String recortar(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max - 1) + "…";
    }

    public static String ip() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            HttpServletRequest request = attributes.getRequest();
            // La dirección viene de una cabecera: si llega algo más largo que la columna, no debe impedir el ingreso.
            String ip = request.getRemoteAddr();
            return ip == null ? null : recortar(ip, 64);
        }
        return null;
    }
}
