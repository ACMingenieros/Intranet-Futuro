export type Permission =
  | 'AULAS_VER' | 'AULAS_GESTIONAR' | 'HORARIOS_GESTIONAR' | 'TODAS_LAS_AULAS'
  | 'ALUMNOS_VER' | 'ALUMNOS_GESTIONAR' | 'ALUMNOS_ELIMINAR' | 'ALUMNOS_ACCESO' | 'APODERADOS'
  | 'PANEL' | 'PANEL_ACTIVO' | 'ASISTENCIA_VER' | 'ASISTENCIA_CORREGIR' | 'JUSTIFICACION_CREAR' | 'JUSTIFICACION_RESOLVER'
  | 'MATADERO_VER' | 'MATADERO_GESTIONAR' | 'MATADERO_RESPUESTAS'
  | 'PAGOS_VER' | 'PAGOS_GESTIONAR' | 'PAGOS_ANULAR' | 'PAGOS_CONFIGURAR'
  | 'REPORTES' | 'EXPORTAR_TODO' | 'USUARIOS' | 'AJUSTES' | 'BITACORA' | 'PORTAL_ALUMNO';

export interface Ref { id: string; nombre: string; }
export interface Me {
  id: string; login: string; nombre: string; tipo: 'PERSONAL' | 'ALUMNO'; rol: string; superadmin: boolean;
  permisos: Permission[]; debeCambiarClave: boolean; enPanel: boolean; panelBloqueado: boolean; aulas: Ref[]; panelAulas: string[]; academia: string;
}
export interface Room extends Ref {
  cicloId: string | null; ciclo: string | null; horaEntrada: string; toleranciaMin: number; activa: boolean; alumnos: number;
}
export interface Cycle extends Ref { inicio: string; fin: string; activo: boolean; aulas: number; }
export type DocumentType = 'DNI' | 'CE' | 'PASAPORTE';
export interface Student {
  id: string; tipoDocumento: DocumentType; dni: string; nombres: string; apellidos: string; carrera: string | null; condicion: string; aulaId: string;
  aula: string; telefono: string | null; estado: 'ACTIVA' | 'PENDIENTE' | 'RETIRADA'; fechaAlta: string;
  mensualidad?: number | null; diaPago?: number | null; cobroDesde?: string | null;
}
export interface Guardian {
  id: string; dni: string | null; nombres: string; apellidos: string; telefono: string | null; parentesco: string;
  alumnos: { id: string; nombres: string; apellidos: string }[];
}
export interface DayRow {
  alumnoId: string; dni: string; nombres: string; apellidos: string; aulaId: string; aula: string; hora: string | null;
  origen: string | null; justificacion: string | null; estado: 'ASISTIO' | 'TARDANZA' | 'FALTA' | 'JUSTIFICADA' | 'SIN_MARCA';
}
export interface SummaryRow {
  alumnoId: string; dni: string; nombres: string; apellidos: string; aula: string;
  asistencias: number; tardanzas: number; faltas: number; justificadas: number;
}
export interface Justification {
  id: string; fecha: string; motivo: string; estado: 'PENDIENTE' | 'APROBADA' | 'RECHAZADA'; alumnoId: string; dni: string;
  nombres: string; apellidos: string; aula: string; creadoPor: string | null; resueltoPor: string | null;
}
export interface Course extends Ref { activo: boolean; }
export interface ExamItem {
  id: string; fecha: string; titulo: string; estado: 'ABIERTO' | 'CERRADO'; preguntas: number; maximo: number;
  cursos: string; aulas: string | null; hojas: number;
}
export interface Question {
  numero?: number; cursoId: string; curso?: string; enunciado: string | null; correcta?: string;
  puntos: number | null; penalidad: number | null;
}
export interface ExamStudent {
  alumnoId: string; dni: string; nombres: string; apellidos: string; aula: string; aulaId: string;
  respuestas: string | null; version: number; nota: number | null;
}
export interface ExamDetail {
  id: string; fecha: string; titulo: string; estado: 'ABIERTO' | 'CERRADO'; preguntas: Question[]; aulaIds: string[];
  alumnos: ExamStudent[]; verClave: boolean; verNotas: boolean; puedeEditarRespuestas: boolean;
}
export interface SavedSheet { alumnoId: string; respuestas: string | null; version: number; nota: number | null; }
export interface ImportRow {
  fila: number; identificador: string; alumnoId: string | null; alumno: string | null; aula: string | null;
  respuestas: string[]; errores: string[]; omitir: boolean; anterior: string | null; version: number;
}
export interface Results {
  desde: string; hasta: string;
  mataderos: { id: string; fecha: string; titulo: string; maximo: number }[];
  alumnos: { alumnoId: string; dni: string; nombres: string; apellidos: string; aula: string;
    notas: Record<string, number>; total: number; maximo: number; rendidos: number; esperados: number; noRendidos: number }[];
}
export interface Charge {
  id: string; alumnoId: string; dni: string; nombres: string; apellidos: string; aula: string; aulaId: string;
  telefono: string | null; periodo: string | null; concepto: string; vence: string; monto: number; pagado: number;
  saldo: number; motivoAnulacion: string | null; estado: 'ANULADO' | 'PAGADO' | 'VENCIDO' | 'PARCIAL' | 'PENDIENTE';
}
export interface Receipt {
  id: string; fecha: string; monto: number; medio: string; referencia: string | null; registradoPor: string | null;
  creadoEn: string; anuladoEn: string | null; anuladoPor: string | null; motivoAnulacion: string | null;
}
export interface Debtor {
  alumnoId: string; dni: string; nombres: string; apellidos: string; telefono: string | null; aula: string; aulaId: string;
  cuotas: number; saldo: number; vence: string;
}
export interface Notices { vencidos: Debtor[]; porVencer: Debtor[]; diasAviso: number; }
export interface PaymentSettings { mensualidad: number; diaPago: number; diasAviso: number; }
export interface UserRow {
  id: string; login: string; nombre: string; rolId: string; rol: string; superadmin: boolean; activo: boolean; debeCambiarClave: boolean;
  ultimoIngreso: string | null; aulaIds: string[]; permisosExtra: string[];
}
export interface AuditRow {
  id: number; fecha: string; usuario: string; rol: string | null; accion: string; entidad: string; descripcion: string;
  antes: string | null; despues: string | null; ip: string | null;
}
export interface AuditPage {
  total: number; porPagina: number; pagina: number; filas: AuditRow[]; usuarios: string[]; acciones: string[]; entidades: string[];
}
export interface RoleRow {
  id: string; nombre: string; descripcion: string | null; superadmin: boolean; usuarios: number; permisos: Permission[];
}
export interface PermissionInfo { codigo: Permission; grupo: string; descripcion: string; }
/** Acceso al portal del alumno: usuario y contraseña inicial = su documento. El personal no ve contraseñas. */
export interface StudentAccess { alumnoId: string; alumno: string; usuario: string; }
