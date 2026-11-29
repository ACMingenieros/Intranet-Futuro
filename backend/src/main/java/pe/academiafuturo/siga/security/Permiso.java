package pe.academiafuturo.siga.security;

public enum Permiso {
    USUARIOS,
    AULAS_VER, AULAS_GESTIONAR,
    ALUMNOS_VER, ALUMNOS_GESTIONAR, APODERADOS,
    /** Puede abrir el panel de marcado. */
    PANEL,
    /** Único permiso de una sesión que está en modo panel. */
    PANEL_ACTIVO,
    ASISTENCIA_VER, ASISTENCIA_CORREGIR, JUSTIFICACION_CREAR, JUSTIFICACION_RESOLVER,
    MATADERO_VER, MATADERO_GESTIONAR, MATADERO_RESPUESTAS,
    PAGOS_VER, PAGOS_GESTIONAR,
    REPORTES, EXPORTAR_TODO, AJUSTES, BITACORA
}
