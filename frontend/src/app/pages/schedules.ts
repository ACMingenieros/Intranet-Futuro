import { Component, computed, HostListener, inject, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Api, errorText } from '../core/api';
import { Auth } from '../core/auth';
import { fecha, today } from '../core/format';
import { Ref } from '../core/models';
import { Ui } from '../core/ui';

interface ClassBlock { aulaId: string; aula: string; desde: string; hasta: string; horaInicio: string; horaFin: string; dias: number[]; ids: string[]; estado: 'VIGENTE' | 'PROXIMO' | 'TERMINADO'; }
interface CalendarItem { aulaId: string; aula: string; fecha: string; hayClase: boolean; detalle: string | null; sinClases: boolean; }
const DAYS = ['Lun', 'Mar', 'Mié', 'Jue', 'Vie', 'Sáb', 'Dom'];
const DAYS_FULL = ['Lunes', 'Martes', 'Miércoles', 'Jueves', 'Viernes', 'Sábado', 'Domingo'];

@Component({
  selector: 'app-schedules', imports: [FormsModule],
  template: `
    <div class="page-title"><div><h1>Calendario de clases</h1><p>{{ manage() ? 'Programa días con clases o sin clases.' : 'Días con clases y sin clases de tus aulas.' }}</p></div>
      @if (manage()) { <div class="title-actions"><button type="button" class="btn" (click)="open('sin-clases')">No hay clases</button><button type="button" class="btn btn-primary" (click)="open()">Programar clases</button></div> }
    </div>
    <section class="surface schedule-calendar">
      <header class="schedule-calendar-head"><div class="schedule-month-nav"><button class="btn" type="button" aria-label="Mes anterior" (click)="moveMonth(-1)">‹</button><h2>{{ monthLabel() }}</h2><button class="btn" type="button" aria-label="Mes siguiente" (click)="moveMonth(1)">›</button></div>
        <select class="schedule-room-filter" aria-label="Filtrar calendario por aula" [ngModel]="roomFilter()" (ngModelChange)="roomFilter.set($event); load()"><option value="">Todas las aulas</option>@for (room of rooms(); track room.id) { <option [value]="room.id">{{ room.nombre }}</option> }</select>
      </header>
      <div class="schedule-calendar-grid schedule-weekdays">@for (d of weekdays; track d) { <span>{{ d }}</span> }</div>
      <div class="schedule-calendar-grid schedule-days">
        @for (d of monthDays(); track d.date) {
          <button type="button" class="schedule-day" [class.outside]="!d.current" [class.selected]="selectedDate() === d.date" [class.has-classes]="dayHasClasses(d.date)" [class.no-classes]="dayHasNoClasses(d.date)" (click)="selectedDate.set(d.date)">
            <span class="schedule-day-number">{{ d.number }}</span>
            @if (dayHasNoClasses(d.date)) { <small>Sin clases</small> }
            @else if (dayHasClasses(d.date)) { <small>Hay clases</small> }
          </button>
        }
      </div>
      <footer class="schedule-legend"><span><i class="legend-class"></i>Hay clases</span><span><i class="legend-off"></i>Sin clases</span></footer>
    </section>
    <section class="surface schedule-selected"><div class="section-heading"><div><h2>{{ selectedDateLabel() }}</h2><p>{{ selectedItems().length }} aula(s)</p></div>
      @if (manage() && selectedItems().some(i => i.sinClases)) { <button type="button" class="btn" (click)="restoreClasses()">Restablecer clases</button> }
    </div>
      @if (selectedItems().length) { <div class="schedule-day-list">@for (item of selectedItems(); track item.aulaId) { <article><strong>{{ item.aula }}</strong><span>{{ item.sinClases ? 'Sin clases' : (item.detalle || 'Hay clases') }}</span>@if (item.sinClases && manage()) { <button class="btn" type="button" (click)="restoreClass(item)">Restablecer</button> }</article> }</div> }
      @else { <p class="empty">No hay clases programadas para esta fecha.</p> }
    </section>
    <section class="surface schedule-blocks"><div class="section-heading"><div><h2>Clases programadas</h2><p>Cada fila es una programación: aula, días, periodo y horario.</p></div>
      <label class="check"><input type="checkbox" [ngModel]="showFinished()" (ngModelChange)="showFinished.set($event)" /> Ver terminadas</label></div>
      @if (visibleBlocks().length) {
        <div class="table-wrap"><table><thead><tr><th>Aula</th><th>Días</th><th>Periodo</th><th>Horario</th><th>Estado</th>@if (manage()) { <th aria-label="Acciones"></th> }</tr></thead><tbody>
          @for (b of visibleBlocks(); track b.ids[0]) {
            <tr><td>{{ b.aula }}</td><td>{{ daysText(b.dias) }}</td><td>{{ date(b.desde) }} al {{ date(b.hasta) }}</td><td>{{ b.horaInicio }}–{{ b.horaFin }}</td>
              <td><span class="tag" [class.green]="b.estado === 'VIGENTE' && !endsSoon(b)" [class.amber]="endsSoon(b)">{{ blockStatus(b) }}</span></td>
              @if (manage()) { <td class="row-actions">@if (b.estado !== 'TERMINADO') { <button type="button" class="btn" (click)="openEnd(b)">Cambiar fin</button><button type="button" class="btn" (click)="removeBlock(b)">Quitar</button> }</td> }</tr>
          }
        </tbody></table></div>
      } @else { <p class="empty">{{ blocks().length ? 'No hay programaciones vigentes.' : 'Todavía no hay clases programadas. Sin clases programadas el panel de marcado no abre.' }}</p> }
    </section>

    @if (dialog()) {
      <div class="schedule-dialog-backdrop" (click)="dialog.set('')">
        <section class="schedule-dialog surface" role="dialog" aria-modal="true" [attr.aria-label]="dialogTitle()" (click)="$event.stopPropagation()">
          <header class="modal-head"><h2>{{ dialogTitle() }}</h2><button type="button" class="modal-close" aria-label="Cerrar" (click)="dialog.set('')">×</button></header>
          <form class="form schedule-form" (ngSubmit)="save()">
            @if (dialog() === 'fin') {
              @if (editing(); as b) { <p class="hint">{{ b.aula }} · {{ daysText(b.dias) }} · {{ b.horaInicio }}–{{ b.horaFin }}<br />Empieza el {{ date(b.desde) }}. Hoy termina el {{ date(b.hasta) }}.</p> }
              <label class="field">Nueva fecha final<input type="date" name="nuevoFin" [(ngModel)]="form.to" [min]="editing()?.desde ?? ''" required /></label>
              <p class="hint">Pon una fecha posterior para extender el periodo (por ejemplo, al empezar el ciclo siguiente) o una anterior para acortarlo.</p>
            } @else if (dialog() === 'clases') {
              <div class="schedule-form-dates"><label class="field">Desde<input type="date" name="desde" [(ngModel)]="form.from" required /></label><label class="field">Hasta<input type="date" name="hasta" [(ngModel)]="form.to" [min]="form.from" required /></label></div>
              <fieldset class="schedule-days-select"><legend>Días de clase</legend><div>@for (day of weekdaysFull; track $index) { <label><input type="checkbox" [checked]="form.days.includes($index + 1)" (change)="toggleDay($index + 1, $any($event.target).checked)" />{{ day }}</label> }</div></fieldset>
            } @else { <label class="field">Fecha<input type="date" name="fechaSinClases" [(ngModel)]="form.from" required /></label> }
            @if (dialog() !== 'fin') { <div class="field"><span>Aulas</span><details class="schedule-room-combo"><summary>{{ roomSummary() }}</summary><div class="schedule-room-menu"><input type="search" name="buscarAula" [(ngModel)]="roomSearch" placeholder="Escribe para buscar aulas" aria-label="Buscar aulas" />@for (room of filteredRooms(); track room.id) { <label><input type="checkbox" [checked]="form.rooms.includes(room.id)" (change)="toggleRoom(room.id, $any($event.target).checked)" />{{ room.nombre }}</label> }@if (!filteredRooms().length) { <small>No se encontraron aulas.</small> }</div></details>@if (form.rooms.length) { <div class="schedule-room-chips">@for (id of form.rooms; track id) { <button type="button" class="chip" (click)="toggleRoom(id, false)">{{ roomName(id) }} <b aria-hidden="true">×</b></button> }</div> }</div> }
            @if (dialog() === 'clases') { <div class="schedule-form-dates"><label class="field">Hora de inicio<input type="time" name="inicio" [(ngModel)]="form.start" required /></label><label class="field">Hora de fin<input type="time" name="fin" [(ngModel)]="form.end" required /></label></div> }
            @else if (dialog() === 'sin-clases') { <label class="field">Motivo (opcional)<input name="reason" [(ngModel)]="form.reason" maxlength="160" placeholder="Feriado, suspensión…" /></label> }
            @if (error()) { <p class="form-error" role="alert">{{ error() }}</p> }
            <div class="form-actions"><button type="button" class="btn" (click)="dialog.set('')">Cancelar</button><button type="submit" class="btn btn-primary" [disabled]="busy()">Guardar</button></div>
          </form>
        </section>
      </div>
    }
  `,
})
export class SchedulesPage implements OnInit {
  @HostListener('document:keydown.escape')
  closeDialog(): void { this.dialog.set(''); }
  private readonly api = inject(Api);
  private readonly auth = inject(Auth);
  private readonly ui = inject(Ui);
  readonly manage = computed(() => this.auth.can('HORARIOS_GESTIONAR'));
  readonly weekdays = DAYS;
  readonly weekdaysFull = DAYS_FULL;
  readonly rooms = signal<Ref[]>([]);
  readonly entries = signal<CalendarItem[]>([]);
  readonly roomFilter = signal('');
  readonly selectedDate = signal(today());
  readonly dialog = signal('');
  readonly error = signal('');
  readonly busy = signal(false);
  roomSearch = '';
  readonly month = signal(today().slice(0, 7) + '-01');
  form = this.emptyForm();
  readonly monthLabel = computed(() => new Intl.DateTimeFormat('es-PE', { month: 'short', year: 'numeric', timeZone: 'UTC' }).format(new Date(this.month() + 'T12:00:00Z')));
  readonly monthDays = computed(() => {
    const month = this.month();
    const start = new Date(month + 'T12:00:00Z');
    const mondayOffset = (start.getUTCDay() + 6) % 7;
    start.setUTCDate(start.getUTCDate() - mondayOffset);
    return Array.from({ length: 42 }, (_, i) => {
      const day = new Date(start); day.setUTCDate(start.getUTCDate() + i);
      const date = day.toISOString().slice(0, 10);
      return { date, number: day.getUTCDate(), current: date.slice(0, 7) === month.slice(0, 7) };
    });
  });
  readonly selectedItems = computed(() => this.entries().filter(e => e.fecha === this.selectedDate() && (!this.roomFilter() || e.aulaId === this.roomFilter())));
  readonly selectedDateLabel = computed(() => new Intl.DateTimeFormat('es-PE', { weekday: 'long', day: 'numeric', month: 'long', year: 'numeric', timeZone: 'UTC' }).format(new Date(this.selectedDate() + 'T12:00:00Z')));
  dialogTitle(): string { return this.dialog() === 'sin-clases' ? 'No hay clases' : this.dialog() === 'fin' ? 'Cambiar fecha final' : 'Programar clases'; }
  readonly date = fecha;
  readonly blocks = signal<ClassBlock[]>([]);
  readonly showFinished = signal(false);
  readonly editing = signal<ClassBlock | null>(null);
  readonly visibleBlocks = computed(() => this.blocks().filter(b => this.showFinished() || b.estado !== 'TERMINADO').filter(b => !this.roomFilter() || b.aulaId === this.roomFilter()));
  daysText(days: number[]): string { return days.length === 7 ? 'Todos los días' : days.map(d => DAYS[d - 1]).join(', '); }
  endsSoon(b: ClassBlock): boolean { if (b.estado === 'TERMINADO') return false; const limit = new Date(today() + 'T12:00:00Z'); limit.setUTCDate(limit.getUTCDate() + 7); return b.hasta <= limit.toISOString().slice(0, 10); }
  blockStatus(b: ClassBlock): string { return b.estado === 'TERMINADO' ? 'Terminada' : b.estado === 'PROXIMO' ? 'Empieza pronto' : this.endsSoon(b) ? 'Termina pronto' : 'Vigente'; }
  openEnd(b: ClassBlock): void { this.editing.set(b); this.form = { ...this.emptyForm(), to: b.hasta }; this.error.set(''); this.dialog.set('fin'); }
  async removeBlock(b: ClassBlock): Promise<void> {
    const started = b.desde < today();
    const ok = await this.ui.ask('Quitar clases programadas',
      `${b.aula}: ${this.daysText(b.dias)}, ${b.horaInicio}–${b.horaFin}. ` + (started
        ? 'Se quitarán las clases desde hoy en adelante. Los días que ya pasaron se conservan para no cambiar las faltas que ya se contaron.'
        : 'Esta programación todavía no empieza: se borrará completa.'), { label: 'Quitar clases', danger: true });
    if (ok === null) return;
    if (await this.ui.run(() => this.api.post('/horarios/clases/eliminar', { ids: b.ids }), 'Clases quitadas')) await this.load();
  }

  ngOnInit(): void { void this.load(); }
  private emptyForm() { return { from: today(), to: today(), days: [1, 2, 3, 4, 5], rooms: [] as string[], start: '08:00', end: '10:00', reason: '' }; }
  async load(): Promise<void> {
    try {
      const [rooms, entries, blocks] = await Promise.all([
        this.rooms().length ? Promise.resolve(this.rooms()) : this.api.get<Ref[]>('/horarios/aulas'),
        this.api.get<CalendarItem[]>('/horarios', { desde: this.month(), hasta: this.lastDay(), aulaId: this.roomFilter() }),
        this.api.get<ClassBlock[]>('/horarios/clases'),
      ]);
      this.rooms.set(rooms); this.entries.set(entries); this.blocks.set(blocks);
      if (!this.form.rooms.length && rooms.length) this.form.rooms = [rooms[0].id];
    } catch (error) {
      this.ui.error(error);
    }
  }
  private lastDay(): string { const date = new Date(this.month() + 'T12:00:00Z'); date.setUTCMonth(date.getUTCMonth() + 1); date.setUTCDate(0); return date.toISOString().slice(0, 10); }
  dayHasClasses(date: string): boolean { return this.entries().some(e => e.fecha === date && e.hayClase && !e.sinClases); }
  dayHasNoClasses(date: string): boolean { return this.entries().some(e => e.fecha === date && e.sinClases); }
  moveMonth(delta: number): void { const d = new Date(this.month() + 'T12:00:00Z'); d.setUTCMonth(d.getUTCMonth() + delta); const next = d.toISOString().slice(0, 7) + '-01'; this.month.set(next); this.selectedDate.set(next); void this.load(); }
  open(kind: 'clases' | 'sin-clases' = 'clases'): void { const date = this.selectedDate(); const weekday = new Date(date + 'T12:00:00Z').getUTCDay() || 7; this.form = { ...this.emptyForm(), from: date, to: date, days: [weekday], rooms: this.roomFilter() ? [this.roomFilter()] : this.rooms().map(room => room.id) }; this.roomSearch = ''; this.error.set(''); this.dialog.set(kind); }
  toggleDay(day: number, checked: boolean): void { this.form.days = checked ? [...new Set([...this.form.days, day])] : this.form.days.filter(d => d !== day); }
  toggleRoom(id: string, checked: boolean): void { this.form.rooms = checked ? [...new Set([...this.form.rooms, id])] : this.form.rooms.filter(r => r !== id); }
  filteredRooms(): Ref[] { const query = this.roomSearch.trim().toLocaleLowerCase(); return this.rooms().filter(room => room.nombre.toLocaleLowerCase().includes(query)); }
  roomName(id: string): string { return this.rooms().find(room => room.id === id)?.nombre ?? 'Aula'; }
  roomSummary(): string { if (!this.rooms().length) return 'No hay aulas disponibles'; return this.form.rooms.length === this.rooms().length ? 'Todas las aulas' : `${this.form.rooms.length} aula(s) seleccionada(s)`; }
  async save(): Promise<void> {
    if (!this.form.rooms.length) return this.error.set('Selecciona al menos un aula.');
    if (this.dialog() === 'fin') return this.saveEnd();
    if (this.dialog() === 'clases' && !this.form.days.length) return this.error.set('Selecciona al menos un día de clase.');
    if (this.dialog() === 'clases' && (!this.form.start || !this.form.end || this.form.end <= this.form.start)) return this.error.set('Indica un rango de horas válido.');
    this.busy.set(true); this.error.set('');
    try {
      if (this.dialog() === 'clases') {
        await this.api.post('/horarios/clases', { desde: this.form.from, hasta: this.form.to, dias: this.form.days, aulas: this.form.rooms, horaInicio: this.form.start, horaFin: this.form.end });
        this.ui.notify('Clases programadas');
      } else {
        const payload = { fecha: this.form.from, aulas: this.form.rooms, motivo: this.form.reason, confirmarRegistros: false };
        const result = await this.api.post<{ requiereConfirmacion: boolean; asistencias: number }>('/horarios/sin-clases', payload);
        if (result.requiereConfirmacion) {
          const confirm = await this.ui.ask('Ya hay asistencias registradas',
            `Hay ${result.asistencias} asistencia(s) en las aulas seleccionadas para esta fecha. Si marcas “No hay clases”, esas marcas se conservarán, pero el día dejará de contar como jornada con clases. ¿Deseas continuar?`,
            { label: 'Marcar no hay clases', danger: true });
          if (confirm === null) return;
          await this.api.post('/horarios/sin-clases', { ...payload, confirmarRegistros: true });
        }
        this.ui.notify('Día sin clases guardado');
      }
      this.dialog.set('');
      await this.load();
    } catch (error) {
      this.ui.error(error);
    } finally {
      this.busy.set(false);
    }
  }
  private async saveEnd(): Promise<void> {
    const block = this.editing();
    if (!block || !this.form.to) return this.error.set('Indica la nueva fecha final.');
    if (this.form.to < block.desde) return this.error.set('La fecha final no puede ser anterior al inicio.');
    this.busy.set(true); this.error.set('');
    try {
      await this.api.put('/horarios/clases/fin', { ids: block.ids, hasta: this.form.to });
      this.ui.notify('Fecha final actualizada');
      this.dialog.set(''); this.editing.set(null);
      await this.load();
    } catch (error) {
      this.error.set(errorText(error));
    } finally {
      this.busy.set(false);
    }
  }
  async restoreClass(item: CalendarItem): Promise<void> { if (await this.ui.run(() => this.api.delete(`/horarios/sin-clases?aulaId=${item.aulaId}&fecha=${item.fecha}`), 'Clases restablecidas')) await this.load(); }
  async restoreClasses(): Promise<void> { for (const item of this.selectedItems().filter(i => i.sinClases)) await this.restoreClass(item); }
}
