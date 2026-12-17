import { Component, computed, inject, input, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Api, errorText } from '../core/api';
import { Auth } from '../core/auth';
import { fecha, matches, today } from '../core/format';
import { DayRow, Room, SummaryRow } from '../core/models';
import { Ui } from '../core/ui';
import { Modal } from '../shared/modal';
import { Status } from '../shared/status';

@Component({
  selector: 'app-attendance',
  imports: [FormsModule, RouterLink, Modal, Status],
  template: `
    <div class="page-title"><div><h1>Registro de asistencia</h1></div>
      <div class="title-actions"><button type="button" class="btn" (click)="export()">Exportar</button></div>
    </div>
    <div class="filter-bar attendance-filters">
      <label class="field grow">Buscar<input type="search" name="q" [ngModel]="query()" (ngModelChange)="query.set($event); page.set(0)" placeholder="Nombre o DNI" /></label>
      <button type="button" class="btn attendance-filter-toggle" aria-controls="attendance-filter-options" [attr.aria-expanded]="filtersOpen()" (click)="filtersOpen.set(!filtersOpen())">
        <span>Filtros</span>
        <svg class="attendance-filter-chevron" [class.open]="filtersOpen()" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="m6 9 6 6 6-6"/></svg>
      </button>
      <div id="attendance-filter-options" class="attendance-filter-options" [class.open]="filtersOpen()">
      <label class="field">Desde<input #desdeInput type="date" name="desde" [max]="maxDate" [(ngModel)]="from" (change)="fromChanged(desdeInput, hastaInput)" /></label>
      <label class="field">Hasta<input #hastaInput type="date" name="hasta" [min]="from" [max]="maxDate" [(ngModel)]="to" (input)="untilChanged(hastaInput)" (change)="untilChanged(hastaInput)" /></label>
      <label class="field">Aula<select name="aula" [(ngModel)]="room" (change)="load()"><option value="">{{ auth.can('TODAS_LAS_AULAS') ? 'Todas' : 'Mis aulas' }}</option>@for (r of rooms(); track r.id) { <option [value]="r.id">{{ r.nombre }}</option> }</select></label>
      <label class="field">Estado<select name="estado" [ngModel]="state()" (ngModelChange)="state.set($event); page.set(0)"><option value="">Todos</option><option value="ASISTIO">Asistido</option><option value="TARDANZA">Tardanza</option><option value="FALTA">Falta</option><option value="JUSTIFICADA">Justificada</option><option value="SIN_MARCA">Sin marca</option></select></label>
      <button type="button" class="btn attendance-reset" aria-label="Restablecer filtros" title="Restablecer filtros" (click)="resetFilters()">
        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
          <path d="M3 4v6h6M3.5 10a8.5 8.5 0 1 1 1 8"/>
        </svg>
      </button>
      </div>
    </div>
    @if (error()) { <p class="form-error" role="alert">{{ error() }}</p> }
    @if (isSingleDay() && scheduleHasClass() === false) { <p class="schedule-off-notice" role="status">No hay clases programadas en esta fecha; no se puede tomar asistencia ni registrar justificaciones.@if (dayRows().length) { Las asistencias que ya existen se mantienen visibles. }</p> }
    <div class="stats-grid attendance-stats">
        @for (c of counts(); track c.label) { <article class="stat-card"><span>{{ c.label }}</span><strong>{{ c.value }}</strong>@if (c.note) { <small>{{ c.note }}</small> }</article> }
      </div>
    @if (isSingleDay()) {
      <section class="surface"><div class="table-wrap"><table>
        <thead><tr><th>Alumno</th><th>Aula</th><th>Hora</th><th>Estado</th><th></th></tr></thead>
        <tbody>
          @for (r of pageRows(dayRows()); track r.alumnoId) {
            <tr>
              <td class="attendance-student"><a class="student-cell-link" [routerLink]="['/alumnos', r.alumnoId]" [attr.aria-label]="'Ver perfil de ' + r.apellidos + ', ' + r.nombres + ', DNI ' + r.dni"><span>{{ r.apellidos }}, {{ r.nombres }}</span><small>{{ r.dni }}</small></a></td><td>{{ r.aula }}</td>
              <td>{{ r.hora ?? '—' }}@if (r.origen === 'MANUAL') { <small class="block">corregida a mano</small> }</td>
              <td><span class="attendance-status"><app-status [value]="r.estado" />@if (r.justificacion === 'PENDIENTE') {
                <span class="pending-note"><button type="button" class="pending-info" aria-label="Justificación pendiente de aprobación" [attr.aria-describedby]="'pending-' + r.alumnoId" title="Justificación pendiente de aprobación">
                  <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="12" cy="12" r="9"/><path d="M12 11v5M12 8h.01"/></svg>
                </button><span class="pending-tooltip" role="tooltip" [id]="'pending-' + r.alumnoId">Justificación pendiente de aprobación</span></span>
              }</span></td>
              <td class="row-actions">
                @if (scheduleHasClass() !== false && auth.can('ASISTENCIA_CORREGIR')) { <button type="button" class="btn" (click)="openFix(r)">Corregir</button> }
                @if (scheduleHasClass() !== false && auth.can('JUSTIFICACION_CREAR') && !r.justificacion && r.estado !== 'ASISTIO') { <button type="button" class="btn" (click)="openExcuse(r)">Justificar</button> }
              </td>
            </tr>
          } @empty { <tr><td colspan="5" class="empty">{{ loading() ? 'Cargando…' : 'Sin registros para esos filtros.' }}</td></tr> }
        </tbody>
      </table></div></section>
    } @else {
      <section class="surface"><div class="table-wrap"><table>
        <thead><tr><th>Alumno</th><th>Aula</th><th>Asistidos</th><th>Tardanzas</th><th>Faltas</th><th>Justificadas</th></tr></thead>
        <tbody>
          @for (r of pageRows(summaryRows()); track r.alumnoId) {
            <tr><td class="attendance-student"><a class="student-cell-link" [routerLink]="['/alumnos', r.alumnoId]" [attr.aria-label]="'Ver perfil de ' + r.apellidos + ', ' + r.nombres + ', DNI ' + r.dni"><span>{{ r.apellidos }}, {{ r.nombres }}</span><small>{{ r.dni }}</small></a></td><td>{{ r.aula }}</td><td>{{ r.asistencias }}</td><td>{{ r.tardanzas }}</td><td [class.down]="r.faltas">{{ r.faltas }}</td><td>{{ r.justificadas }}</td></tr>
          } @empty { <tr><td colspan="6" class="empty">{{ loading() ? 'Cargando…' : 'Sin registros para esos filtros.' }}</td></tr> }
        </tbody>
      </table></div></section>
    }
    @if (totalRows > pageSize) {
      <nav class="pager attendance-pager" aria-label="Paginación de asistencias">
        <button type="button" class="btn" [disabled]="currentPage === 0" (click)="page.set(currentPage - 1)">Anterior</button>
        <span aria-live="polite">Página {{ currentPage + 1 }} de {{ totalPages }} · {{ totalRows }} alumnos</span>
        <button type="button" class="btn" [disabled]="currentPage + 1 >= totalPages" (click)="page.set(currentPage + 1)">Siguiente</button>
      </nav>
    }
    @if (fixing(); as r) {
      <app-modal title="Corregir asistencia" (closed)="fixing.set(null)">
        <form class="form" (ngSubmit)="saveFix(r)">
          <p><b>{{ r.apellidos }}, {{ r.nombres }}</b> · {{ date(appliedTo) }}</p>
          <label class="field">Estado<select name="estado" [(ngModel)]="fix.estado"><option value="ASISTIO">Asistido</option><option value="TARDANZA">Tardanza</option>@if (r.hora) { <option value="">Quitar la marca</option> }</select></label>
          @if (fix.estado) { <label class="field">Hora de llegada<input type="time" name="hora" [(ngModel)]="fix.hora" required /></label> }
          <label class="field">Motivo (queda en el registro de actividad)<input name="motivo" [(ngModel)]="fix.motivo" maxlength="300" required autocomplete="off" /></label>
          @if (formError()) { <p class="form-error" role="alert">{{ formError() }}</p> }
          <div class="form-actions"><button type="button" class="btn" (click)="fixing.set(null)">Cancelar</button><button type="submit" class="btn btn-primary">Guardar corrección</button></div>
        </form>
      </app-modal>
    }
    @if (excusing(); as r) {
      <app-modal title="Registrar justificación" (closed)="excusing.set(null)">
        <form class="form" (ngSubmit)="saveExcuse(r)">
          <p><b>{{ r.apellidos }}, {{ r.nombres }}</b> · {{ date(appliedTo) }}</p>
          <label class="field">Motivo<input name="motivo" [(ngModel)]="excuse" maxlength="300" required autocomplete="off" /></label>
          <p class="hint">Queda pendiente hasta que el director o el superadministrador la apruebe.</p>
          @if (formError()) { <p class="form-error" role="alert">{{ formError() }}</p> }
          <div class="form-actions"><button type="button" class="btn" (click)="excusing.set(null)">Cancelar</button><button type="submit" class="btn btn-primary">Registrar</button></div>
        </form>
      </app-modal>
    }
  `,
})
export class AttendancePage implements OnInit {
  readonly auth = inject(Auth);
  private readonly api = inject(Api);
  private readonly ui = inject(Ui);
  /** Aula elegida desde el enlace (?aula=). */
  readonly aula = input<string>();
  readonly date = fecha;
  readonly maxDate = today();
  readonly rooms = signal<Room[]>([]);
  readonly daily = signal<DayRow[]>([]);
  readonly summary = signal<SummaryRow[]>([]);
  readonly query = signal('');
  readonly state = signal('');
  readonly error = signal('');
  readonly formError = signal('');
  readonly loading = signal(true);
  readonly scheduleHasClass = signal<boolean | null>(null);
  readonly filtersOpen = signal(false);
  readonly fixing = signal<DayRow | null>(null);
  readonly excusing = signal<DayRow | null>(null);
  from = today();
  to = today();
  appliedFrom = today();
  appliedTo = today();
  room = '';
  fix = { estado: 'ASISTIO', hora: '', motivo: '' };
  excuse = '';
  private request = 0;

  readonly pageSize = 10;
  readonly page = signal(0);
  get totalRows(): number { return (this.isSingleDay() ? this.dayRows() : this.summaryRows()).length; }
  get totalPages(): number { return Math.max(1, Math.ceil(this.totalRows / this.pageSize)); }
  get currentPage(): number { return Math.min(this.page(), this.totalPages - 1); }

  pageRows<T>(rows: T[]): T[] {
    const start = this.currentPage * this.pageSize;
    return rows.slice(start, start + this.pageSize);
  }

  isSingleDay(): boolean { return this.appliedFrom === this.appliedTo; }
  private found = <T extends { nombres: string; apellidos: string; dni: string }>(rows: T[]) =>
    rows.filter(r => matches(`${r.apellidos} ${r.nombres} ${r.dni}`, this.query().trim()));
  readonly dayRows = computed(() => this.found(this.daily()).filter(r => !this.state() || r.estado === this.state()));
  readonly summaryRows = computed(() => {
    const state = this.state();
    const pendingIds = new Set(this.daily().filter(r => r.estado === 'SIN_MARCA').map(r => r.alumnoId));
    return this.found(this.summary()).filter(r => {
      if (!state) return true;
      if (state === 'ASISTIO') return r.asistencias > 0;
      if (state === 'TARDANZA') return r.tardanzas > 0;
      if (state === 'FALTA') return r.faltas > 0;
      if (state === 'JUSTIFICADA') return r.justificadas > 0;
      return state === 'SIN_MARCA' && pendingIds.has(r.alumnoId);
    });
  });
  readonly counts = computed(() => {
    if (this.isSingleDay()) {
      const of = (s: DayRow['estado']) => this.daily().filter(r => r.estado === s).length;
      return [
        { label: 'Asistidos', value: of('ASISTIO') }, { label: 'Tardanzas', value: of('TARDANZA') },
        { label: 'Faltas', value: of('FALTA') }, { label: 'Justificadas', value: of('JUSTIFICADA') }, { label: 'Sin marca', value: of('SIN_MARCA') },
      ];
    }
    const rows = this.summary();
    return [
      { label: 'Asistidos', value: rows.reduce((sum, r) => sum + r.asistencias, 0) }, { label: 'Tardanzas', value: rows.reduce((sum, r) => sum + r.tardanzas, 0) },
      { label: 'Faltas', value: rows.reduce((sum, r) => sum + r.faltas, 0) }, { label: 'Justificadas', value: rows.reduce((sum, r) => sum + r.justificadas, 0) },
      { label: 'Sin marca', value: this.daily().filter(r => r.estado === 'SIN_MARCA').length, note: `Al ${this.date(this.appliedTo)}` },
    ];
  });

  async ngOnInit(): Promise<void> {
    this.room = this.aula() ?? '';
    await Promise.all([this.load(), this.ui.run(async () => this.rooms.set(await this.api.get<Room[]>('/aulas')))]);
  }
  resetFilters(): void {
    this.query.set(''); this.state.set(''); this.room = this.aula() ?? '';
    this.from = this.to = today();
    void this.load();
  }
  fromChanged(desdeInput: HTMLInputElement, hastaInput: HTMLInputElement): void {
    this.from = desdeInput.value;
    this.to = '';
    hastaInput.value = '';
    hastaInput.min = desdeInput.value;
    hastaInput.focus();
    try { hastaInput.showPicker(); } catch { /* Algunos navegadores solo permiten abrirlo manualmente. */ }
  }
  untilChanged(hastaInput: HTMLInputElement): void {
    const selected = hastaInput.value;
    if (!selected || selected < this.from || selected > this.maxDate) return;
    this.to = selected;
    if (this.appliedFrom !== this.from || this.appliedTo !== selected) void this.load();
  }
  async load(): Promise<void> {
    this.page.set(0);
    if (!this.from || !this.to || this.from > this.to) {
      ++this.request; this.loading.set(false); this.error.set('La fecha inicial no puede ser posterior a la fecha final.'); this.daily.set([]); this.summary.set([]); return;
    }
    const request = ++this.request;
    this.appliedFrom = this.from;
    this.appliedTo = this.to;
    this.loading.set(true);
    this.error.set('');
    this.scheduleHasClass.set(null);
    try {
      if (this.isSingleDay()) {
        const [rows, schedule] = await Promise.all([
          this.api.get<DayRow[]>('/asistencia', { fecha: this.appliedTo, aulaId: this.room }),
          this.api.get<{ hayClase: boolean }>('/asistencia/estado', { fecha: this.appliedTo, aulaId: this.room }),
        ]);
        if (request === this.request) { this.daily.set(rows); this.scheduleHasClass.set(schedule.hayClase); }
      } else {
        const [rows, pending, schedule] = await Promise.all([
          this.api.get<SummaryRow[]>('/asistencia/resumen', { desde: this.appliedFrom, hasta: this.appliedTo, aulaId: this.room }),
          this.api.get<DayRow[]>('/asistencia', { fecha: this.appliedTo, aulaId: this.room }),
          this.api.get<{ hayClase: boolean }>('/asistencia/estado', { fecha: this.appliedTo, aulaId: this.room }),
        ]);
        if (request === this.request) {
          this.summary.set(rows);
          this.daily.set(pending);
          this.scheduleHasClass.set(schedule.hayClase);
        }
      }
    } catch (e) {
      if (request === this.request) { this.error.set(errorText(e)); this.daily.set([]); this.summary.set([]); this.scheduleHasClass.set(null); }
    } finally {
      if (request === this.request) this.loading.set(false);
    }
  }
  export(): void {
    const range = { desde: this.appliedFrom, hasta: this.appliedTo };
    void this.ui.run(() => this.api.download('/exportar/asistencia', { ...range, aulaId: this.room }), 'Archivo descargado');
  }
  openFix(row: DayRow): void {
    this.fix = { estado: row.estado === 'TARDANZA' ? 'TARDANZA' : 'ASISTIO', hora: row.hora?.slice(0, 5) ?? '', motivo: '' };
    this.formError.set('');
    this.fixing.set(row);
  }
  openExcuse(row: DayRow): void { this.excuse = ''; this.formError.set(''); this.excusing.set(row); }
  async saveFix(row: DayRow): Promise<void> {
    if (this.fix.estado && !this.fix.hora) return this.formError.set('Indica la hora de llegada.');
    if (!this.fix.motivo.trim()) return this.formError.set('Escribe el motivo de la corrección.');
    try {
      await this.api.put('/asistencia', { alumnoId: row.alumnoId, fecha: this.appliedTo, estado: this.fix.estado || null, hora: this.fix.estado ? this.fix.hora : null, motivo: this.fix.motivo });
      this.fixing.set(null);
      this.ui.notify('Corrección guardada y anotada en el registro');
      await this.load();
    } catch (e) { this.formError.set(errorText(e)); }
  }
  async saveExcuse(row: DayRow): Promise<void> {
    if (!this.excuse.trim()) return this.formError.set('Escribe el motivo.');
    try {
      await this.api.post('/justificaciones', { alumnoId: row.alumnoId, fecha: this.appliedTo, motivo: this.excuse });
      this.excusing.set(null);
      this.ui.notify('Justificación registrada');
      await this.load();
    } catch (e) { this.formError.set(errorText(e)); }
  }
}
