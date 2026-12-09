import { Routes } from '@angular/router';
import { needs } from './core/auth';
import { AttendancePage } from './pages/attendance';
import { AuditPage } from './pages/audit';
import { ExamDetailPage, leaveGrid } from './pages/exam-detail';
import { ExamEditorPage } from './pages/exam-editor';
import { ExamsPage } from './pages/exams';
import { GuardiansPage } from './pages/guardians';
import { HomePage } from './pages/home';
import { JustificationsPage } from './pages/justifications';
import { MarkPage } from './pages/mark';
import { PaymentsPage } from './pages/payments';
import { ReportsPage } from './pages/reports';
import { ResultsPage } from './pages/results';
import { RolesPage } from './pages/roles';
import { RoomsPage } from './pages/rooms';
import { SchedulesPage } from './pages/schedules';
import { SettingsPage } from './pages/settings';
import { StudentPage } from './pages/student';
import { StudentsPage } from './pages/students';
import { UsersPage } from './pages/users';

export const routes: Routes = [
  { path: '', component: HomePage, title: 'Inicio' },
  { path: 'marcar', component: MarkPage, title: 'Marcar asistencia', canActivate: [needs('PANEL')] },
  { path: 'asistencia', component: AttendancePage, title: 'Registro de asistencia', canActivate: [needs('ASISTENCIA_VER')] },
  { path: 'justificaciones', component: JustificationsPage, title: 'Justificaciones', canActivate: [needs('ASISTENCIA_VER')] },
  { path: 'alumnos', component: StudentsPage, title: 'Estudiantes', canActivate: [needs('ALUMNOS_VER')] },
  { path: 'alumnos/:id', component: StudentPage, title: 'Ficha del estudiante', canActivate: [needs('ALUMNOS_VER')] },
  { path: 'apoderados', component: GuardiansPage, title: 'Apoderados', canActivate: [needs('APODERADOS')] },
  { path: 'aulas', component: RoomsPage, title: 'Aulas y ciclos', canActivate: [needs('AULAS_GESTIONAR')] },
  { path: 'mataderos', component: ExamsPage, title: 'Mataderos', canActivate: [needs('MATADERO_VER')] },
  { path: 'mataderos/nuevo', component: ExamEditorPage, title: 'Nuevo matadero', canActivate: [needs('MATADERO_GESTIONAR')] },
  { path: 'mataderos/:id', component: ExamDetailPage, title: 'Matadero', canActivate: [needs('MATADERO_VER')], canDeactivate: [leaveGrid] },
  { path: 'mataderos/:id/editar', component: ExamEditorPage, title: 'Editar matadero', canActivate: [needs('MATADERO_GESTIONAR')] },
  { path: 'resultados', component: ResultsPage, title: 'Resultados', canActivate: [needs('MATADERO_VER')] },
  { path: 'horarios', component: SchedulesPage, title: 'Horarios', canActivate: [needs('AULAS_VER')] },
  { path: 'pagos', component: PaymentsPage, title: 'Pagos', canActivate: [needs('PAGOS_VER')] },
  { path: 'reportes', component: ReportsPage, title: 'Reportes', canActivate: [needs('REPORTES')] },
  { path: 'usuarios', component: UsersPage, title: 'Usuarios', canActivate: [needs('USUARIOS')] },
  { path: 'roles', component: RolesPage, title: 'Roles y permisos', canActivate: [needs('USUARIOS')] },
  { path: 'bitacora', component: AuditPage, title: 'Registro de actividad', canActivate: [needs('BITACORA')] },
  { path: 'configuracion', component: SettingsPage, title: 'Configuración', canActivate: [needs('AJUSTES')] },
  { path: '**', redirectTo: '' },
];
