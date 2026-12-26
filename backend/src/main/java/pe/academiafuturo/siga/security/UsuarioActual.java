package pe.academiafuturo.siga.security;

import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

/**
 * Estado del usuario leído de la base de datos en cada solicitud.
 * alumnoId distinto de nulo = cuenta de alumno: solo entra a su portal.
 */
public record UsuarioActual(UUID id, String login, String nombre, String rol, boolean superadmin, UUID alumnoId,
                            UUID sesionId, boolean debeCambiarClave, Set<UUID> aulas, Set<UUID> panelAulas,
                            boolean panelBloqueado, Set<Permiso> concedidos) {

    public boolean esAlumno() {
        return alumnoId != null;
    }

    public boolean enPanel() {
        return !panelAulas.isEmpty();
    }

    public Set<Permiso> permisos() {
        if (debeCambiarClave) return Set.of();
        if (esAlumno()) return EnumSet.of(Permiso.PORTAL_ALUMNO);
        if (enPanel()) return EnumSet.of(panelBloqueado ? Permiso.PANEL_BLOQUEADO : Permiso.PANEL_ACTIVO);
        return concedidos;
    }

    public boolean puede(Permiso permiso) {
        return permisos().contains(permiso);
    }

    /** Sin TODAS_LAS_AULAS, la persona solo ve las aulas que tiene asignadas. */
    public boolean todasLasAulas() {
        return concedidos.contains(Permiso.TODAS_LAS_AULAS);
    }

    public boolean veAula(UUID aulaId) {
        return todasLasAulas() || aulas.contains(aulaId);
    }

    /** Todos los permisos asignables menos el panel: el superadministrador no marca asistencia. */
    public static Set<Permiso> deSuperadmin() {
        Set<Permiso> todos = EnumSet.noneOf(Permiso.class);
        for (Permiso p : Permiso.values()) if (p.asignable() && p != Permiso.PANEL) todos.add(p);
        return todos;
    }
}
