package pe.academiafuturo.siga.security;

import static pe.academiafuturo.siga.security.Permiso.*;

import java.util.EnumSet;
import java.util.Set;

/** Matriz fija de permisos. El servidor la aplica en cada solicitud. */
public enum Rol {
    SUPERADMIN(EnumSet.complementOf(EnumSet.of(PANEL, PANEL_ACTIVO))),
    DIRECTOR(EnumSet.of(AULAS_VER, ALUMNOS_VER, ASISTENCIA_VER, JUSTIFICACION_RESOLVER, MATADERO_VER,
            MATADERO_GESTIONAR, MATADERO_RESPUESTAS, PAGOS_VER, REPORTES, BITACORA)),
    SECRETARIA(EnumSet.of(AULAS_VER, ALUMNOS_VER, ALUMNOS_GESTIONAR, APODERADOS, ASISTENCIA_VER,
            JUSTIFICACION_CREAR, PAGOS_VER, PAGOS_GESTIONAR, REPORTES, HORARIOS_GESTIONAR)),
    AUXILIAR(EnumSet.of(AULAS_VER, ALUMNOS_VER, PANEL, ASISTENCIA_VER, ASISTENCIA_CORREGIR,
            JUSTIFICACION_CREAR, MATADERO_VER, MATADERO_RESPUESTAS, PAGOS_VER));

    private final Set<Permiso> permisos;

    Rol(Set<Permiso> permisos) {
        this.permisos = Set.copyOf(permisos);
    }

    public Set<Permiso> permisos() {
        return permisos;
    }
}
