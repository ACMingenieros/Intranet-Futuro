package pe.academiafuturo.siga.security;

import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

/** Estado del usuario leído de la base de datos en cada solicitud. */
public record UsuarioActual(UUID id, String login, String nombre, Rol rol, UUID sesionId,
                            boolean debeCambiarClave, Set<UUID> aulas, Set<UUID> panelAulas,
                            Set<Permiso> extras) {

    public boolean enPanel() {
        return !panelAulas.isEmpty();
    }

    public Set<Permiso> permisos() {
        if (debeCambiarClave) return Set.of();
        if (enPanel()) return EnumSet.of(Permiso.PANEL_ACTIVO);
        Set<Permiso> todos = EnumSet.noneOf(Permiso.class);
        todos.addAll(rol.permisos());
        todos.addAll(extras);
        return todos;
    }

    public boolean puede(Permiso permiso) {
        return permisos().contains(permiso);
    }

    /** El auxiliar solo ve las aulas que tiene asignadas. */
    public boolean todasLasAulas() {
        return rol != Rol.AUXILIAR;
    }

    public boolean veAula(UUID aulaId) {
        return todasLasAulas() || aulas.contains(aulaId);
    }
}
