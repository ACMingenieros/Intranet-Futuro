import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Api, errorText } from '../core/api';
import { Auth } from '../core/auth';
import { addDays, fecha, matches, today } from '../core/format';

/** Abre con los últimos 30 días: así las pendientes de días anteriores no quedan ocultas. */
const DEFAULT_FROM = () => addDays(today(), -30);
import { Justification, Student } from '../core/models';
import { Ui } from '../core/ui';
import { Modal } from '../shared/modal';
import { Status } from '../shared/status';

@Component({
  selector: 'app-justifications',
  imports: [FormsModule, RouterLink, Modal, Status],
  template: `
    <div class="page-title"><div><h1>Justificaciones</h1><p>{{ pending() }} pendiente(s)</p></div>
      @if (auth.can('JUSTIFICACION_CREAR')) { <div class="title-actions"><button type="button" class="btn btn-primary" (click)="open()">Nueva justificación</button></div> }
    </div>
    <div class="filter-bar attendance-filters">
      <label class="field grow">Buscar<input type="search" name="buscar" [ngModel]="query()" (ngModelChange)="query.set($event); page.set(0)" placeholder="Nombre o DNI" /></label>
      <button type="button" class="btn attendance-filter-toggle" aria-controls="justification-filter-options" [attr.aria-expanded]="filtersOpen()" (click)="filtersOpen.set(!filtersOpen())">
        <span>Filtros</span><svg class="attendance-filter-chevron" [class.open]="filtersOpen()" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="m6 9 6 6 6-6"/></svg>
      </button>
      <div id="justification-filter-options" class="attendance-filter-options" [class.open]="filtersOpen()">
        <label class="field">Desde<input #desdeInput type="date" name="desde" [max]="maxDate" [(ngModel)]="from" (change)="fromChanged(desdeInput, hastaInput)" /></label>
        <label class="field">Hasta<input #hastaInput type="date" name="hasta" [min]="from" [max]="maxDate" [(ngModel)]="to" (input)="untilChanged(hastaInput)" (change)="untilChanged(hastaInput)" /></label>
        <label class="field">Estado<select name="estado" [ngModel]="state()" (ngModelChange)="state.set($event); page.set(0)"><option value="">Todos</option><option value="PENDIENTE">Pendiente</option><option value="APROBADA">Aprobada</option><option value="RECHAZADA">Rechazada</option></select></label>
        <button type="button" class="btn attendance-reset" aria-label="Restablecer filtros" title="Restablecer filtros" (click)="resetFilters()"><svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M3 4v6h6M3.5 10a8.5 8.5 0 1 1 1 8"/></svg></button>
      </div>
    </div>
    <section class="surface"><div class="table-wrap"><table>
      <thead><tr><th>Fecha</th><th>Alumno</th><th>Motivo</th><th>Registrada por</th><th>Estado</th><th></th></tr></thead>
      <tbody>
        @for (j of pageRows(); track j.id) {
          <tr><td>{{ date(j.fecha) }}</td><td class="attendance-student justification-student"><a class="student-cell-link" [routerLink]="['/alumnos', j.alumnoId]" [attr.aria-label]="'Ver perfil de ' + j.apellidos + ', ' + j.nombres + ', DNI ' + j.dni"><span>{{ j.apellidos }}, {{ j.nombres }}</span><small>{{ j.aula }}</small></a></td><td class="wrap">{{ j.motivo }}</td><td>{{ j.creadoPor ?? '—' }}</td>
            <td><app-status [value]="j.estado" /></td>
            <td class="row-actions">@if (j.estado === 'PENDIENTE' && auth.can('JUSTIFICACION_RESOLVER')) { <button type="button" class="btn btn-primary" (click)="openReview(j, true)">Aprobar</button><button type="button" class="btn" (click)="openReview(j, false)">Rechazar</button> }</td></tr>
        } @empty { <tr><td colspan="6" class="empty">No hay justificaciones para esos filtros.</td></tr> }
      </tbody>
    </table></div></section>
    @if (filtered().length > pageSize) {
      <nav class="pager attendance-pager" aria-label="Paginación de justificaciones">
        <button type="button" class="btn" [disabled]="currentPage === 0" (click)="page.set(currentPage - 1)">Anterior</button>
        <span aria-live="polite">Página {{ currentPage + 1 }} de {{ totalPages }} · {{ filtered().length }} justificaciones</span>
        <button type="button" class="btn" [disabled]="currentPage + 1 >= totalPages" (click)="page.set(currentPage + 1)">Siguiente</button>
      </nav>
    }
    @if (creating()) {
      <app-modal title="Nueva justificación" (closed)="creating.set(false)">
        <form class="form" (ngSubmit)="save()">
          <div class="field"><span>Alumno</span><button type="button" class="student-picker-trigger" (click)="openStudentPicker()">
            @if (selectedStudent(); as student) { <span><strong>{{ student.apellidos }}, {{ student.nombres }}</strong><small>{{ student.dni }} · {{ student.aula }}</small></span> }
            @else { <span>Seleccionar alumno</span> }
            <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="m9 18 6-6-6-6"/></svg>
          </button></div>
          <label class="field">Fecha de la inasistencia<input type="date" name="fecha" [(ngModel)]="day" required /></label>
          <label class="field">Motivo<input name="motivo" [(ngModel)]="reason" maxlength="300" required autocomplete="off" /></label>
          @if (error()) { <p class="form-error" role="alert">{{ error() }}</p> }
          <div class="form-actions"><button type="button" class="btn" (click)="creating.set(false)">Cancelar</button><button type="submit" class="btn btn-primary">Registrar</button></div>
        </form>
      </app-modal>
    }
    @if (pickingStudent()) {
      <app-modal title="Seleccionar alumno" [wide]="true" (closed)="pickingStudent.set(false)">
        <div class="student-picker-filters">
          <label class="field grow">Buscar<input type="search" [ngModel]="studentQuery()" (ngModelChange)="studentQuery.set($event)" placeholder="Nombre o DNI" autocomplete="off" /></label>
          <label class="field">Aula<select [ngModel]="studentRoom()" (ngModelChange)="studentRoom.set($event)"><option value="">Todas las aulas</option>@for (room of studentRooms(); track room.id) { <option [value]="room.id">{{ room.name }}</option> }</select></label>
        </div>
        @if (studentError()) { <p class="form-error" role="alert">{{ studentError() }}</p> }
        <div class="student-modal-list">
          @for (student of filteredStudents(); track student.id) {
            <button type="button" class="student-modal-row" [class.selected]="selectedStudent()?.id === student.id" (click)="chooseStudent(student)">
              <span class="student-picker-option"><strong>{{ student.apellidos }}, {{ student.nombres }}</strong><small>{{ student.dni }} · {{ student.aula }}</small></span><span class="student-picker-check" aria-hidden="true">{{ selectedStudent()?.id === student.id ? '✓' : '›' }}</span>
            </button>
          } @empty { <p class="empty">{{ studentsLoading() ? 'Cargando alumnos…' : 'No hay alumnos para esos filtros.' }}</p> }
        </div>
      </app-modal>
    }
    @if (reviewing(); as review) {
      <app-modal [title]="review.approve ? 'Aprobar justificación' : 'Rechazar justificación'" (closed)="reviewing.set(null)">
        <div class="justification-review">
          <div class="justification-review-person"><span>Alumno</span><strong>{{ review.item.apellidos }}, {{ review.item.nombres }}</strong><small>{{ review.item.dni }} · {{ review.item.aula }}</small></div>
          <div class="justification-review-detail"><span>Fecha de la inasistencia</span><strong>{{ date(review.item.fecha) }}</strong></div>
          <div class="justification-review-detail"><span>Motivo registrado</span><p>{{ review.item.motivo }}</p></div>
        </div>
        <div class="form-actions"><button type="button" class="btn" [disabled]="resolving()" (click)="reviewing.set(null)">Cancelar</button><button type="button" class="btn" [class.btn-primary]="review.approve" [class.btn-danger]="!review.approve" [disabled]="resolving()" (click)="confirmResolution()">{{ review.approve ? 'Aprobar' : 'Rechazar' }}</button></div>
      </app-modal>
    }
  `,
})
export class JustificationsPage {
  readonly auth = inject(Auth);
  private readonly api = inject(Api);
  private readonly ui = inject(Ui);
  readonly date = fecha;
  readonly maxDate = today();
  readonly rows = signal<Justification[]>([]);
  readonly pending = computed(() => this.rows().filter(r => r.estado === 'PENDIENTE').length);
  readonly query = signal('');
  readonly state = signal('');
  readonly filtersOpen = signal(false);
  readonly page = signal(0);
  readonly pageSize = 10;
  readonly appliedFrom = signal(DEFAULT_FROM());
  readonly appliedTo = signal(today());
  readonly filtered = computed(() => this.rows().filter(j =>
    matches(`${j.apellidos} ${j.nombres} ${j.dni}`, this.query().trim()) &&
    (!this.state() || j.estado === this.state()) &&
    (!this.appliedFrom() || j.fecha >= this.appliedFrom()) &&
    (!this.appliedTo() || j.fecha <= this.appliedTo())
  ));
  readonly pageRows = computed(() => this.filtered().slice(this.currentPage * this.pageSize, (this.currentPage + 1) * this.pageSize));
  get totalPages(): number { return Math.max(1, Math.ceil(this.filtered().length / this.pageSize)); }
  get currentPage(): number { return Math.min(this.page(), this.totalPages - 1); }
  readonly creating = signal(false);
  readonly reviewing = signal<{ item: Justification; approve: boolean } | null>(null);
  readonly resolving = signal(false);
  readonly pickingStudent = signal(false);
  readonly selectedStudent = signal<Student | null>(null);
  readonly students = signal<Student[]>([]);
  readonly studentsLoading = signal(false);
  readonly studentError = signal('');
  readonly studentQuery = signal('');
  readonly studentRoom = signal('');
  readonly studentRooms = computed(() => [...new Map(this.students().map(s => [s.aulaId, { id: s.aulaId, name: s.aula }])).values()].sort((a, b) => a.name.localeCompare(b.name)));
  readonly filteredStudents = computed(() => this.students().filter(s =>
    (!this.studentRoom() || s.aulaId === this.studentRoom()) &&
    matches(`${s.apellidos} ${s.nombres} ${s.dni}`, this.studentQuery().trim())
  ));
  readonly error = signal('');
  day = today();
  from = DEFAULT_FROM();
  to = today();
  reason = '';

  fromChanged(desdeInput: HTMLInputElement, hastaInput: HTMLInputElement): void {
    this.from = desdeInput.value;
    this.to = '';
    hastaInput.value = '';
    hastaInput.min = this.from;
    hastaInput.focus();
    try { hastaInput.showPicker(); } catch { /* El calendario queda enfocado si el navegador no admite showPicker. */ }
  }
  untilChanged(hastaInput: HTMLInputElement): void {
    const selected = hastaInput.value;
    if (!selected || selected < this.from || selected > this.maxDate) return;
    this.to = selected;
    this.appliedFrom.set(this.from);
    this.appliedTo.set(selected);
    this.page.set(0);
  }
  resetFilters(): void {
    this.query.set(''); this.state.set(''); this.from = DEFAULT_FROM(); this.to = today();
    this.appliedFrom.set(this.from); this.appliedTo.set(this.to); this.page.set(0);
  }

  constructor() { void this.load(); }
  async load(): Promise<void> {
    await this.ui.run(async () => this.rows.set(await this.api.get<Justification[]>('/justificaciones')));
  }
  open(): void { this.selectedStudent.set(null); this.day = today(); this.reason = ''; this.error.set(''); this.creating.set(true); }
  async openStudentPicker(): Promise<void> {
    this.studentQuery.set(''); this.studentRoom.set(''); this.studentError.set('');
    this.pickingStudent.set(true);
    if (this.students().length) return;
    this.studentsLoading.set(true);
    try { this.students.set(await this.api.get<Student[]>('/alumnos')); }
    catch (e) { this.studentError.set(errorText(e)); }
    finally { this.studentsLoading.set(false); }
  }
  chooseStudent(student: Student): void { this.selectedStudent.set(student); this.pickingStudent.set(false); }
  async save(): Promise<void> {
    if (!this.selectedStudent()) return this.error.set('Elige un alumno.');
    if (!this.reason.trim()) return this.error.set('Escribe el motivo.');
    try {
      await this.api.post('/justificaciones', { alumnoId: this.selectedStudent()!.id, fecha: this.day, motivo: this.reason });
      this.creating.set(false);
      this.ui.notify('Justificación registrada');
      await this.load();
    } catch (e) { this.error.set(errorText(e)); }
  }
  openReview(item: Justification, approve: boolean): void { this.reviewing.set({ item, approve }); }
  async confirmResolution(): Promise<void> {
    const review = this.reviewing();
    if (!review || this.resolving()) return;
    this.resolving.set(true);
    const saved = await this.ui.run(() => this.api.post(`/justificaciones/${review.item.id}/resolver`, { aprobar: review.approve }), 'Justificación resuelta');
    if (saved) { this.reviewing.set(null); await this.load(); }
    this.resolving.set(false);
  }
}
