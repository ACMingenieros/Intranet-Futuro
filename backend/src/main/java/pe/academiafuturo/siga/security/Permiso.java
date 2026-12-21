package pe.academiafuturo.siga.security;

/**
 * Catálogo de permisos. Cada rol (que crea el superadministrador) es una lista de estos permisos;
 * el servidor los revisa en cada solicitud. Los marcados como internos no se asignan a mano.
 */
public enum Permiso {
    AULAS_VER("Aulas y horarios", "Ver aulas, ciclos y horarios"),
    AULAS_GESTIONAR("Aulas y horarios", "Crear, editar y eliminar aulas y ciclos"),
    HORARIOS_GESTIONAR("Aulas y horarios", "Programar clases, cambiar su fecha final, quitarlas y marcar días sin clases"),
    TODAS_LAS_AULAS("Aulas y horarios", "Trabajar con todas las aulas. Sin este permiso, la persona solo ve las aulas que se le asignen"),

    ALUMNOS_VER("Estudiantes", "Ver la lista y la ficha de los estudiantes"),
    ALUMNOS_GESTIONAR("Estudiantes", "Registrar, editar e importar estudiantes, subir su foto y crear condiciones"),
    ALUMNOS_ELIMINAR("Estudiantes", "Eliminar estudiantes que no tienen historial"),
    ALUMNOS_ACCESO("Estudiantes", "Generar o restablecer la contraseña del portal del estudiante"),
    APODERADOS("Estudiantes", "Ver y gestionar apoderados"),

    PANEL("Asistencia", "Abrir el panel de marcado de asistencia"),
    ASISTENCIA_VER("Asistencia", "Ver el registro de asistencia y las justificaciones"),
    ASISTENCIA_CORREGIR("Asistencia", "Corregir la asistencia a mano (con motivo)"),
    JUSTIFICACION_CREAR("Asistencia", "Registrar justificaciones"),
    JUSTIFICACION_RESOLVER("Asistencia", "Aprobar o rechazar justificaciones"),

    MATADERO_VER("Mataderos", "Ver mataderos y resultados (solo los cerrados, salvo que también los gestione)"),
    MATADERO_GESTIONAR("Mataderos", "Crear, editar, cerrar y eliminar mataderos y cursos; ver la clave de respuestas"),
    MATADERO_RESPUESTAS("Mataderos", "Registrar o importar las respuestas de los alumnos"),

    PAGOS_VER("Pagos", "Ver cuotas, pagos y deudores"),
    PAGOS_GESTIONAR("Pagos", "Crear cuotas y registrar pagos"),
    PAGOS_ANULAR("Pagos", "Anular cuotas y recibos"),
    PAGOS_CONFIGURAR("Pagos", "Cambiar el monto y el día de pago de la mensualidad"),

    REPORTES("Reportes y sistema", "Ver reportes y exportar listas de estudiantes"),
    EXPORTAR_TODO("Reportes y sistema", "Descargar todos los datos en un Excel"),
    USUARIOS("Reportes y sistema", "Crear y editar usuarios del personal (solo con roles que no superen los suyos)"),
    AJUSTES("Reportes y sistema", "Cambiar la configuración y cargar o quitar los datos de ejemplo"),
    BITACORA("Reportes y sistema", "Ver el registro de actividad"),

    /** Interno: único permiso de una sesión que está en modo panel. */
    PANEL_ACTIVO(null, null),
    /** Interno: el panel lleva 15 minutos sin uso; solo se puede reabrir o cerrar con la contraseña. */
    PANEL_BLOQUEADO(null, null),
    /** Interno: única puerta de una cuenta de alumno. */
    PORTAL_ALUMNO(null, null);

    private final String grupo;
    private final String descripcion;

    Permiso(String grupo, String descripcion) {
        this.grupo = grupo;
        this.descripcion = descripcion;
    }

    public String grupo() {
        return grupo;
    }

    public String descripcion() {
        return descripcion;
    }

    /** Se puede poner en un rol o dar a una persona. */
    public boolean asignable() {
        return grupo != null;
    }
}
