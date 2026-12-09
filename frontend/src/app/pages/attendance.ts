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
    <div class="page-title"><div><h1>Registro de asistencia</h1><p>Falta: alumno sin marca en un día pasado en que su aula sí tuvo marcas.</p></div>
      <div class="title-actions"><button type="button" class="btn" (click)="export()">Exportar</button></div>
    </div>
    <div class="tabs" role="tablist">
      <button type="button" role="tab" [attr.aria-selected]="view() === 'dia'" (click)="show('dia')">Por día</button>
      <button type="button" role="tab" [attr.aria-selected]="view() === 'resumen'" (click)="show('resumen')">Resumen por fechas</button>
    </div>
    <div class="filter-bar">
      @if (view() === 'dia') {
        <label class="field">Fecha<input type="date" name="dia" [max]="maxDate" [(ngModel)]="day" (change)="load()" /></label>
      } @else {
        <label class="field">Desde<input type="date" name="desde" [(ngModel)]="from" (change)="load()" /></label>
        <label class="field">Hasta<input type="date" name="hasta" [(ngModel)]="to" (change)="load()" /></label>
      }
      <label class="field">Aula<select name="aula" [(ngModel)]="room" (change)="load()"><option value="">{{ auth.can('TODAS_LAS_AULAS') ? 'Todas' : 'Mis aulas' }}</option>@for (r of rooms(); track r.id) { <option [value]="r.id">{{ r.nombre }}</option> }</select></label>
      <label class="field">Buscar<input type="search" name="q" [ngModel]="query()" (ngModelChange)="query.set($event)" placeholder="Nombre o DNI" /></label>
      @if (view() === 'dia') { <label class="field">Estado<select name="estado" [ngModel]="state()" (ngModelChange)="state.set($event)"><option value="">Todos</option><option value="ASISTIO">Asistido</option><option value="TARDANZA">Tardanza</option><option value="FALTA">Falta</option><option value="JUSTIFICADA">Justificada</option><option value="SIN_MARCA">Sin marca</option></select></label> }
    </div>
    @if (error()) { <p class="form-error" role="alert">{{ error() }}</p> }
    @if (view() === 'dia') {
      <div class="stats-grid">
        @for (c of counts(); track c.label) { <article class="stat-card"><span>{{ c.label }}</span><strong>{{ c.value }}</strong></article> }
      </div>
      <section class="surface"><div class="table-wrap"><table>
        <thead><tr><th>Alumno</th><th>Aula</th><th>Hora</th><th>Estado</th><th></th></tr></thead>
        <tbody>
          @for (r of dayRows(); track r.alumnoId) {
            <tr>
              <td><a [routerLink]="['/alumnos', r.alumnoId]">{{ r.apellidos }}, {{ r.nombres }}</a><small class="block">{{ r.dni }}</small></td><td>{{ r.aula }}</td>
              <td>{{ r.hora ?? '—' }}@if (r.origen === 'MANUAL') { <small class="block">corregida a mano</small> }</td>
              <td><app-status [value]="r.estado" />@if (r.justificacion === 'PENDIENTE') { <small class="block">justificación pendiente</small> }</td>
              <td class="row-actions">
                @if (auth.can('ASISTENCIA_CORREGIR')) { <button type="button" class="btn" (click)="openFix(r)">Corregir</button> }
                @if (auth.can('JUSTIFICACION_CREAR') && !r.justificacion && r.estado !== 'ASISTIO') { <button type="button" class="btn" (click)="openExcuse(r)">Justificar</button> }
              </td>
            </tr>
          } @empty { <tr><td colspan="5" class="empty">{{ loading() ? 'Cargando…' : 'Sin registros para esos filtros.' }}</td></tr> }
        </tbody>
      </table></div></section>
    } @else {
      <section class="surface"><div class="table-wrap"><table>
        <thead><tr><th>Alumno</th><th>Aula</th><th>Asistidos</th><th>Tardanzas</th><th>Faltas</th><th>Justificadas</th></tr></thead>
        <tbody>
          @for (r of summaryRows(); track r.alumnoId) {
            <tr><td><a [routerLink]="['/alumnos', r.alumnoId]">{{ r.apellidos }}, {{ r.nombres }}</a><small class="block">{{ r.dni }}</small></td><td>{{ r.aula }}</td><td>{{ r.asistencias }}</td><td>{{ r.tardanzas }}</td><td [class.down]="r.faltas">{{ r.faltas }}</td><td>{{ r.justificadas }}</td></tr>
          } @empty { <tr><td colspan="6" class="empty">{{ loading() ? 'Cargando…' : 'Sin registros para esos filtros.' }}</td></tr> }
        </tbody>
      </table></div></section>
    }
    @if (fixing(); as r) {
      <app-modal title="Corregir asistencia" (closed)="fixing.set(null)">
        <form class="form" (ngSubmit)="saveFix(r)">
          <p><b>{{ r.apellidos }}, {{ r.nombres }}</b> · {{ date(day) }}</p>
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
          <p><b>{{ r.apellidos }}, {{ r.nombres }}</b> · {{ date(day) }}</p>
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
  readonly view = signal<'dia' | 'resumen'>('dia');
  readonly rooms = signal<Room[]>([]);
  readonly daily = signal<DayRow[]>([]);
  readonly summary = signal<SummaryRow[]>([]);
  readonly query = signal('');
  readonly state = signal('');
  readonly error = signal('');
  readonly formError = signal('');
  readonly loading = signal(true);
  readonly fixing = signal<DayRow | null>(null);
  readonly excusing = signal<DayRow | null>(null);
  day = today();
  from = today().slice(0, 8) + '01';
  to = today();
  room = '';
  fix = { estado: 'ASISTIO', hora: '', motivo: '' };
  excuse = '';
  private request = 0;

  private found = <T extends { nombres: string; apellidos: string; dni: string }>(rows: T[]) =>
    rows.filter(r => matches(`${r.apellidos} ${r.nombres} ${r.dni}`, this.query().trim()));
  readonly dayRows = computed(() => this.found(this.daily()).filter(r => !this.state() || r.estado === this.state()));
  readonly summaryRows = computed(() => this.found(this.summary()));
  readonly counts = computed(() => {
    const of = (s: DayRow['estado']) => this.daily().filter(r => r.estado === s).length;
    return [
      { label: 'Asistidos', value: of('ASISTIO') }, { label: 'Tardanzas', value: of('TARDANZA') },
      { label: 'Faltas', value: of('FALTA') }, { label: 'Justificadas', value: of('JUSTIFICADA') }, { label: 'Sin marca', value: of('SIN_MARCA') },
    ];
  });

  async ngOnInit(): Promise<void> {
    this.room = this.aula() ?? '';
    await Promise.all([this.load(), this.ui.run(async () => this.rooms.set(await this.api.get<Room[]>('/aulas')))]);
  }
  show(view: 'dia' | 'resumen'): void { this.view.set(view); void this.load(); }
  async load(): Promise<void> {
    if (!this.day) return;
    const request = ++this.request;
    this.loading.set(true);
    this.error.set('');
    try {
      if (this.view() === 'dia') {
        const rows = await this.api.get<DayRow[]>('/asistencia', { fecha: this.day, aulaId: this.room });
        if (request === this.request) this.daily.set(rows);
      } else {
        const rows = await this.api.get<SummaryRow[]>('/asistencia/resumen', { desde: this.from, hasta: this.to, aulaId: this.room });
        if (request === this.request) this.summary.set(rows);
      }
    } catch (e) {
      if (request === this.request) { this.error.set(errorText(e)); this.daily.set([]); this.summary.set([]); }
    } finally {
      if (request === this.request) this.loading.set(false);
    }
  }
  export(): void {
    const range = this.view() === 'dia' ? { desde: this.day, hasta: this.day } : { desde: this.from, hasta: this.to };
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
      await this.api.put('/asistencia', { alumnoId: row.alumnoId, fecha: this.day, estado: this.fix.estado || null, hora: this.fix.estado ? this.fix.hora : null, motivo: this.fix.motivo });
      this.fixing.set(null);
      this.ui.notify('Corrección guardada y anotada en el registro');
      await this.load();
    } catch (e) { this.formError.set(errorText(e)); }
  }
  async saveExcuse(row: DayRow): Promise<void> {
    if (!this.excuse.trim()) return this.formError.set('Escribe el motivo.');
    try {
      await this.api.post('/justificaciones', { alumnoId: row.alumnoId, fecha: this.day, motivo: this.excuse });
      this.excusing.set(null);
      this.ui.notify('Justificación registrada');
      await this.load();
    } catch (e) { this.formError.set(errorText(e)); }
  }
}
