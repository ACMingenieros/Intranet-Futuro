import { CommonModule } from '@angular/common';
import { Component } from '@angular/core';
import { FormsModule } from '@angular/forms';

type View = 'resumen' | 'organizacion' | 'estudiantes' | 'apoderados' | 'matriculas' | 'personal' |
  'asistencias' | 'academico' | 'simulacros' | 'comunicaciones' | 'portales' | 'reportes' | 'configuracion';
type AttendanceMode = 'lista' | 'qr';
type PortalMode = 'estudiante' | 'apoderado';

interface NavItem { id: View; label: string; icon: string; group: string; }
interface Student { id: string; name: string; document: string; group: string; cycle: string; sede: string; status: string; }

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

  readonly navigation: NavItem[] = [
    { id: 'resumen', label: 'Resumen', icon: '▦', group: 'Inicio' },
    { id: 'organizacion', label: 'Organización', icon: '⌂', group: 'Gestión' },
    { id: 'estudiantes', label: 'Estudiantes', icon: '◉', group: 'Gestión' },
    { id: 'apoderados', label: 'Apoderados', icon: '♧', group: 'Gestión' },
    { id: 'matriculas', label: 'Matrículas', icon: '▤', group: 'Gestión' },
    { id: 'personal', label: 'Personal y accesos', icon: '♙', group: 'Gestión' },
    { id: 'asistencias', label: 'Asistencia', icon: '✓', group: 'Académico' },
    { id: 'academico', label: 'Notas y cursos', icon: '▥', group: 'Académico' },
    { id: 'simulacros', label: 'Simulacros', icon: '◎', group: 'Académico' },
    { id: 'comunicaciones', label: 'Comunicaciones', icon: '✉', group: 'Académico' },
    { id: 'portales', label: 'Portales', icon: '◇', group: 'Consulta' },
    { id: 'reportes', label: 'Reportes', icon: '▧', group: 'Consulta' },
    { id: 'configuracion', label: 'Configuración', icon: '⚙', group: 'Sistema' },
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
    { title: 'Resultados del simulacro 01', audience: 'Estudiantes y apoderados', channel: 'WhatsApp', date: '12 ene 2027', status: 'Borrador' },
    { title: 'Cambio de horario · Intensivo A', audience: 'Grupo Intensivo A', channel: 'Comunicado', date: '15 ene 2027', status: 'Borrador' },
  ];

  get current(): NavItem { return this.navigation.find(item => item.id === this.view)!; }
  get filteredStudents(): Student[] {
    const query = this.search.trim().toLocaleLowerCase('es');
    return this.students.filter(student => (this.selectedSede === 'Todas las sedes' || student.sede === this.selectedSede)
      && (!query || `${student.name} ${student.document} ${student.group}`.toLocaleLowerCase('es').includes(query)));
  }
  get attendanceStudents(): Student[] { return this.students.filter(student => student.group === 'Intensivo A'); }
  get presentCount(): number { return this.attendanceStudents.length - this.absent.size; }

  openPreview(): void { this.preview = true; this.view = 'resumen'; }
  backToLogin(): void { this.preview = false; this.mobileMenu = false; this.modal = ''; }
  navigate(view: View): void { this.view = view; this.search = ''; this.mobileMenu = false; this.modal = ''; }
  toggleAbsent(id: string, event: Event): void {
    const next = new Set(this.absent);
    (event.target as HTMLInputElement).checked ? next.add(id) : next.delete(id);
    this.absent = next;
  }
  showModal(title: string): void { this.modal = title; }
  closeModal(): void { this.modal = ''; }
}
