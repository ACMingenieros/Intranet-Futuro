export const ZONE = 'America/Lima';

export const CAREERS = [
  'Administración', 'Agronomía', 'Arquitectura', 'Contabilidad', 'Derecho', 'Economía', 'Educación Inicial',
  'Educación Primaria', 'Educación Secundaria', 'Enfermería', 'Idiomas', 'Ingeniería Agroindustrial',
  'Ingeniería Ambiental', 'Ingeniería Civil', 'Ingeniería Sanitaria', 'Ingeniería de Sistemas', 'Medicina Humana',
  'Obstetricia', 'Psicología', 'Turismo', 'Veterinaria', 'Otros',
];
export const CONDITIONS = ['CPU', 'Pre', 'Colegiales'];
/** Tipos de documento: etiqueta y formato que exige el backend. */
export const DOCUMENT_TYPES = {
  DNI: { label: 'DNI', max: 8, pattern: '[0-9]{8}', numeric: true, hint: '8 dígitos' },
  CE: { label: 'Carné de extranjería', max: 9, pattern: '[0-9]{9}', numeric: true, hint: '9 dígitos' },
  PASAPORTE: { label: 'Pasaporte', max: 12, pattern: '[A-Za-z0-9]{6,12}', numeric: false, hint: '6 a 12 letras o números' },
} as const;
export const PAYMENT_METHODS = ['Efectivo', 'Yape', 'Plin', 'Transferencia', 'Tarjeta'];
export const RELATIONSHIPS = ['Madre', 'Padre', 'Tutor', 'Hermano(a)', 'Tío(a)', 'Abuelo(a)', 'Otro'];

export const ROLE_LABEL: Record<string, string> = {
  SUPERADMIN: 'Superadministrador', DIRECTOR: 'Director', SECRETARIA: 'Secretaría', AUXILIAR: 'Auxiliar',
};
export const STATUS_LABEL: Record<string, string> = {
  ACTIVA: 'Activa', PENDIENTE: 'Pendiente', RETIRADA: 'Retirada', ASISTIO: 'Asistido', TARDANZA: 'Tardanza',
  FALTA: 'Falta', JUSTIFICADA: 'Justificada', SIN_MARCA: 'Sin marca', SIN_TOMA: 'Sin toma', APROBADA: 'Aprobada', RECHAZADA: 'Rechazada',
  ABIERTO: 'Abierto', CERRADO: 'Cerrado', PAGADO: 'Pagado', VENCIDO: 'Vencido', PARCIAL: 'Parcial', ANULADO: 'Anulado',
};
export const STATUS_COLOR: Record<string, string> = {
  ACTIVA: 'green', PENDIENTE: 'amber', RETIRADA: '', ASISTIO: 'green', TARDANZA: 'amber', FALTA: 'red', JUSTIFICADA: 'blue',
  SIN_MARCA: '', SIN_TOMA: 'amber', APROBADA: 'green', RECHAZADA: 'red', ABIERTO: 'amber', CERRADO: 'green', PAGADO: 'green',
  VENCIDO: 'red', PARCIAL: 'amber', ANULADO: '',
};

/** Fecha de hoy en la academia, como AAAA-MM-DD. */
export function today(): string {
  return new Intl.DateTimeFormat('en-CA', { timeZone: ZONE, year: 'numeric', month: '2-digit', day: '2-digit' }).format(new Date());
}
export function addDays(date: string, days: number): string {
  const value = new Date(date + 'T12:00:00Z');
  value.setUTCDate(value.getUTCDate() + days);
  return value.toISOString().slice(0, 10);
}
export function fecha(value: string | null | undefined): string {
  if (!value) return '—';
  const [y, m, d] = value.slice(0, 10).split('-');
  return `${d}/${m}/${y}`;
}
export function fechaLarga(value: string): string {
  return new Intl.DateTimeFormat('es-PE', { timeZone: 'UTC', weekday: 'long', day: 'numeric', month: 'long', year: 'numeric' })
    .format(new Date(value.slice(0, 10) + 'T12:00:00Z'));
}
export function fechaHora(value: string | null | undefined): string {
  if (!value) return '—';
  return new Intl.DateTimeFormat('es-PE', { timeZone: ZONE, day: '2-digit', month: '2-digit', year: 'numeric',
    hour: '2-digit', minute: '2-digit', second: '2-digit', hourCycle: 'h23' }).format(new Date(value));
}
export function money(value: number | null | undefined): string {
  return value === null || value === undefined ? '—'
    : 'S/ ' + value.toLocaleString('en-US', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
}
export function num(value: number | null | undefined): string {
  return value === null || value === undefined ? '—' : String(Math.round(value * 100) / 100);
}
/** Búsqueda sin tildes ni mayúsculas; todas las palabras deben aparecer. */
export function matches(text: string, query: string): boolean {
  const plain = (s: string) => s.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase();
  const haystack = plain(text);
  return plain(query).split(/\s+/).every(word => haystack.includes(word));
}
/** Convierte un bloque pegado desde Excel (tabulaciones) o texto separado por ; o , en filas. */
export function parseTable(text: string): string[][] {
  const lines = text.replace(/\r\n?/g, '\n').split('\n');
  while (lines.length && !lines[lines.length - 1].trim()) lines.pop();
  const separator = text.includes('\t') ? '\t' : text.includes(';') ? ';' : ',';
  return lines.filter(line => line.trim()).map(line => line.split(separator).map(cell => cell.trim()));
}
