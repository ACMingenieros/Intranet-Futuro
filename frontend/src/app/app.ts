import { CommonModule } from '@angular/common';
import { Component } from '@angular/core';
import { FormsModule } from '@angular/forms';

type View = 'resumen' | 'organizacion' | 'estudiantes' | 'apoderados' | 'matriculas' | 'personal' |
  'asistencias' | 'academico' | 'simulacros' | 'comunicaciones' | 'portales' | 'reportes' | 'configuracion';
type AttendanceMode = 'lista' | 'qr';
type PortalMode = 'estudiante' | 'apoderado';

interface NavChild { id: string; label: string; }
interface NavModule { id: View; label: string; number: string; children: NavChild[]; }
interface Student { id: string; name: string; document: string; group: string; cycle: string; sede: string; status: string; }
interface Matadero { id: string; title: string; cycle: string; date: string; questions: number; alternatives: number; status: string; }
interface ExamResult { examId: string; student: string; document: string; type: string; correct: number; wrong: number; blank: number; score: number; }

@Component({
  selector: 'app-root',
  imports: [CommonModule, FormsModule],
  styleUrl: './app.scss',
  templateUrl: './app.html',
})
export class App {
  preview = false;
  view: View = 'resumen';
  attendanceMode: AttendanceMode = 'lista';
  portalMode: PortalMode = 'estudiante';
  selectedSede = 'Todas las sedes';
  search = '';
  mobileMenu = false;
  modal = '';
  absent = new Set<string>(['EST-004']);
  expandedModule: View | null = 'resumen';
  submodule = 'general';
  selectedExam = 'MAT-02';
  resultQuery = '';
  sortDescending = true;
  correct = 70;
  wrong = 20;
  blank = 10;
  pointsCorrect = 4;
  penaltyWrong = 1;
  selectedFileName = '';

  readonly navigation: NavModule[] = [
    { id: 'resumen', label: 'Inicio', number: '01', children: [{ id: 'general', label: 'Resumen general' }] },
    { id: 'organizacion', label: 'Organización', number: '02', children: [{ id: 'sedes', label: 'Sedes' }, { id: 'periodos', label: 'Períodos y ciclos' }, { id: 'grupos', label: 'Grupos y horarios' }] },
    { id: 'estudiantes', label: 'Estudiantes', number: '03', children: [{ id: 'fichas', label: 'Fichas de estudiantes' }, { id: 'carnes', label: 'Carnés QR' }] },
    { id: 'apoderados', label: 'Apoderados', number: '04', children: [{ id: 'directorio', label: 'Directorio' }, { id: 'vinculos', label: 'Vínculos y avisos' }] },
    { id: 'matriculas', label: 'Matrículas', number: '05', children: [{ id: 'inscripciones', label: 'Inscripciones' }, { id: 'traslados', label: 'Traslados e historial' }, { id: 'importacion', label: 'Importación' }] },
    { id: 'personal', label: 'Personal y accesos', number: '06', children: [{ id: 'usuarios', label: 'Usuarios' }, { id: 'roles', label: 'Roles y sedes' }] },
    { id: 'asistencias', label: 'Asistencia', number: '07', children: [{ id: 'lista', label: 'Pase por lista' }, { id: 'qr', label: 'Escaneo QR' }, { id: 'justificaciones', label: 'Justificaciones' }] },
    { id: 'academico', label: 'Gestión académica', number: '08', children: [{ id: 'cursos', label: 'Cursos' }, { id: 'evaluaciones', label: 'Evaluaciones y notas' }] },
    { id: 'simulacros', label: 'Mataderos', number: '09', children: [{ id: 'programacion', label: 'Programación' }, { id: 'resultados', label: 'Resultados' }, { id: 'puntajes', label: 'Esquemas de puntaje' }, { id: 'ranking', label: 'Ranking y evolución' }, { id: 'importar', label: 'Importar Excel' }] },
    { id: 'comunicaciones', label: 'Comunicaciones', number: '10', children: [{ id: 'comunicados', label: 'Comunicados' }, { id: 'notificaciones', label: 'Notificaciones' }] },
    { id: 'portales', label: 'Portales', number: '11', children: [{ id: 'estudiante', label: 'Portal estudiante' }, { id: 'apoderado', label: 'Portal apoderado' }] },
    { id: 'reportes', label: 'Reportes', number: '12', children: [{ id: 'asistencia', label: 'Asistencia' }, { id: 'rendimiento', label: 'Rendimiento' }, { id: 'comparativas', label: 'Comparativas por sede' }] },
    { id: 'configuracion', label: 'Configuración', number: '13', children: [{ id: 'parametros', label: 'Parámetros' }, { id: 'auditoria', label: 'Auditoría' }, { id: 'integraciones', label: 'Integraciones' }] },
  ];

  readonly moduleIcons: Record<View, string> = {
    resumen: 'home', organizacion: 'building', estudiantes: 'users', apoderados: 'heart',
    matriculas: 'clipboard', personal: 'shield', asistencias: 'check', academico: 'book',
    simulacros: 'target', comunicaciones: 'message', portales: 'monitor', reportes: 'chart',
    configuracion: 'settings',
  };

  readonly childIcons: Record<string, string> = {
    general: 'chart', sedes: 'building', periodos: 'calendar', grupos: 'users',
    fichas: 'id', carnes: 'qr', directorio: 'users', vinculos: 'heart',
    inscripciones: 'clipboard', traslados: 'arrows', importacion: 'upload',
    usuarios: 'users', roles: 'shield', lista: 'check', qr: 'qr', justificaciones: 'file',
    cursos: 'book', evaluaciones: 'file', programacion: 'calendar', resultados: 'chart',
    puntajes: 'target', ranking: 'trophy', importar: 'upload', comunicados: 'message',
    notificaciones: 'bell', estudiante: 'id', apoderado: 'heart', asistencia: 'check',
    rendimiento: 'chart', comparativas: 'arrows', parametros: 'settings',
    auditoria: 'shield', integraciones: 'monitor',
  };

  readonly mataderos: Matadero[] = [
    { id: 'MAT-01', title: 'Matadero de diagnóstico 01', cycle: '2027-I', date: '04 ene 2027', questions: 100, alternatives: 5, status: 'Publicado' },
    { id: 'MAT-02', title: 'Matadero general 02', cycle: '2027-I', date: '18 ene 2027', questions: 100, alternatives: 5, status: 'En revisión' },
    { id: 'MAT-03', title: 'Matadero general 03', cycle: '2027-I', date: '01 feb 2027', questions: 100, alternatives: 5, status: 'Programado' },
  ];

  readonly examResults: ExamResult[] = [
    { examId: 'MAT-01', student: 'Camila Torres Salazar', document: '74291836', type: 'Ordinaria', correct: 78, wrong: 15, blank: 7, score: 312.5 },
    { examId: 'MAT-01', student: 'Diego Ramírez Vega', document: '71826495', type: 'Ordinaria', correct: 71, wrong: 20, blank: 9, score: 281 },
    { examId: 'MAT-01', student: 'Mateo Quispe Rojas', document: '73518642', type: 'Ordinaria', correct: 65, wrong: 26, blank: 9, score: 247 },
    { examId: 'MAT-02', student: 'Camila Torres Salazar', document: '74291836', type: 'Ordinaria', correct: 84, wrong: 10, blank: 6, score: 346 },
    { examId: 'MAT-02', student: 'Diego Ramírez Vega', document: '71826495', type: 'Ordinaria', correct: 76, wrong: 18, blank: 6, score: 302 },
    { examId: 'MAT-02', student: 'Mateo Quispe Rojas', document: '73518642', type: 'Ordinaria', correct: 70, wrong: 20, blank: 10, score: 270 },
    { examId: 'MAT-02', student: 'Valeria Chávez León', document: '76382914', type: 'Ordinaria', correct: 74, wrong: 16, blank: 10, score: 296 },
  ];

  readonly students: Student[] = [
    { id: 'EST-001', name: 'Camila Torres Salazar', document: '74291836', group: 'Intensivo A', cycle: '2027-I', sede: 'Centro', status: 'Activa' },
    { id: 'EST-002', name: 'Diego Ramírez Vega', document: '71826495', group: 'Intensivo A', cycle: '2027-I', sede: 'Centro', status: 'Activa' },
    { id: 'EST-003', name: 'Valeria Chávez León', document: '76382914', group: 'Semestral B', cycle: '2027-I', sede: 'Norte', status: 'Activa' },
    { id: 'EST-004', name: 'Mateo Quispe Rojas', document: '73518642', group: 'Intensivo A', cycle: '2027-I', sede: 'Centro', status: 'Activa' },
    { id: 'EST-005', name: 'Lucía Mendoza Flores', document: '74829531', group: 'Semestral B', cycle: '2027-I', sede: 'Norte', status: 'Pendiente' },
  ];

  readonly guardians = [
    { name: 'María Salazar Paredes', document: '40912568', students: 'Camila Torres Salazar', phone: '999 000 123', status: 'Autorizada' },
    { name: 'Rosa Vega Medina', document: '41823579', students: 'Diego Ramírez Vega', phone: '999 000 456', status: 'Autorizada' },
    { name: 'Elena Rojas Huamán', document: '42156783', students: 'Mateo Quispe Rojas', phone: '999 000 789', status: 'Pendiente' },
  ];

  readonly staff = [
    { name: 'Ana Paredes', role: 'Administradora', sede: 'Todas', status: 'Activo' },
    { name: 'Jorge Medina', role: 'Docente', sede: 'Centro', status: 'Activo' },
    { name: 'Carla Huamán', role: 'Secretaría', sede: 'Norte', status: 'Activo' },
    { name: 'Luis Herrera', role: 'Operador de asistencia', sede: 'Centro', status: 'Activo' },
  ];

  readonly classes = [
    { time: '07:30 – 09:00', course: 'Razonamiento matemático', group: 'Intensivo A', room: 'Aula 204', teacher: 'Jorge Medina', mode: 'Lista', status: 'En curso' },
    { time: '09:15 – 10:45', course: 'Comprensión lectora', group: 'Semestral B', room: 'Aula 103', teacher: 'Patricia León', mode: 'QR', status: 'Programada' },
    { time: '11:00 – 12:30', course: 'Física', group: 'Intensivo A', room: 'Laboratorio', teacher: 'Jorge Medina', mode: 'QR', status: 'Programada' },
  ];

  readonly communications = [
    { title: 'Inicio del ciclo 2027-I', audience: 'Todos los estudiantes', channel: 'WhatsApp', date: '08 ene 2027', status: 'Programado' },
    { title: 'Resultados del matadero 01', audience: 'Estudiantes y apoderados', channel: 'WhatsApp', date: '12 ene 2027', status: 'Borrador' },
    { title: 'Cambio de horario · Intensivo A', audience: 'Grupo Intensivo A', channel: 'Comunicado', date: '15 ene 2027', status: 'Borrador' },
  ];

  get current(): NavModule { return this.navigation.find(item => item.id === this.view)!; }
  get currentSubmodule(): string { return this.current.children.find(item => item.id === this.submodule)?.label ?? this.current.children[0].label; }
  get currentMatadero(): Matadero { return this.mataderos.find(item => item.id === this.selectedExam)!; }
  get filteredResults(): ExamResult[] {
    const query = this.resultQuery.trim().toLocaleLowerCase('es');
    return this.examResults.filter(row => row.examId === this.selectedExam && (!query || `${row.student} ${row.document}`.toLocaleLowerCase('es').includes(query)))
      .sort((a, b) => this.sortDescending ? b.score - a.score : a.score - b.score);
  }
  get ranking(): ExamResult[] { return this.examResults.filter(row => row.examId === this.selectedExam).sort((a, b) => b.score - a.score); }
  get scorePreview(): number { return Math.max(0, this.correct * this.pointsCorrect - this.wrong * this.penaltyWrong); }
  get questionCount(): number { return Number(this.correct) + Number(this.wrong) + Number(this.blank); }
  get filteredStudents(): Student[] {
    const query = this.search.trim().toLocaleLowerCase('es');
    return this.students.filter(student => (this.selectedSede === 'Todas las sedes' || student.sede === this.selectedSede)
      && (!query || `${student.name} ${student.document} ${student.group}`.toLocaleLowerCase('es').includes(query)));
  }
  get attendanceStudents(): Student[] { return this.students.filter(student => student.group === 'Intensivo A'); }
  get presentCount(): number { return this.attendanceStudents.length - this.absent.size; }

  openPreview(): void { this.preview = true; this.view = 'resumen'; this.submodule = 'general'; this.expandedModule = 'resumen'; }
  backToLogin(): void { this.preview = false; this.mobileMenu = false; this.modal = ''; }
  toggleModule(view: View): void { this.expandedModule = this.expandedModule === view ? null : view; }
  navigate(view: View, submodule?: string): void {
    this.view = view;
    this.submodule = submodule ?? this.navigation.find(item => item.id === view)!.children[0].id;
    this.expandedModule = view;
    if (view === 'asistencias') this.attendanceMode = this.submodule === 'qr' ? 'qr' : 'lista';
    if (view === 'portales') this.portalMode = this.submodule === 'apoderado' ? 'apoderado' : 'estudiante';
    this.search = ''; this.mobileMenu = false; this.modal = '';
  }
  toggleAbsent(id: string, event: Event): void {
    const next = new Set(this.absent);
    (event.target as HTMLInputElement).checked ? next.add(id) : next.delete(id);
    this.absent = next;
  }
  showModal(title: string): void { this.modal = title; }
  closeModal(): void { this.modal = ''; }
  selectFile(event: Event): void {
    this.selectedFileName = (event.target as HTMLInputElement).files?.[0]?.name ?? '';
  }
}
