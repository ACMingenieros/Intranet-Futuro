import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { Api, errorText } from '../core/api';
import { Auth } from '../core/auth';
import { fecha, matches, num, today } from '../core/format';
import { Results, Room } from '../core/models';
import { Ui } from '../core/ui';

@Component({
  selector: 'app-results',
  imports: [FormsModule, RouterLink],
  template: `
    <div class="page-title"><div><h1>Resultados</h1><p>{{ auth.can('MATADERO_GESTIONAR') ? 'Incluye mataderos abiertos y cerrados.' : 'Solo mataderos cerrados.' }}</p></div>
      <div class="title-actions"><button type="button" class="btn" (click)="export()">Exportar a Excel</button></div>
    </div>
    <div class="filter-bar attendance-filters results-filters">
      <label class="field grow">Buscar<input type="search" name="q" [ngModel]="query()" (ngModelChange)="query.set($event)" placeholder="Nombre o DNI" /></label>
      <button type="button" class="btn attendance-filter-toggle" aria-controls="results-filter-options" [attr.aria-expanded]="filtersOpen()" (click)="filtersOpen.set(!filtersOpen())">
        <span>Filtros</span><svg class="attendance-filter-chevron" [class.open]="filtersOpen()" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="m6 9 6 6 6-6"/></svg>
      </button>
      <div id="results-filter-options" class="attendance-filter-options" [class.open]="filtersOpen()">
        <label class="field">Desde<input #desdeInput type="date" name="desde" [max]="maxDate" [(ngModel)]="from" (change)="fromChanged(desdeInput, hastaInput)" /></label>
        <label class="field">Hasta<input #hastaInput type="date" name="hasta" [min]="from" [max]="maxDate" [(ngModel)]="to" (input)="untilChanged(hastaInput)" (change)="untilChanged(hastaInput)" /></label>
        <label class="field">Aula<select name="aula" [(ngModel)]="room" (change)="load()"><option value="">{{ auth.can('TODAS_LAS_AULAS') ? 'Todas' : 'Mis aulas' }}</option>@for (r of rooms(); track r.id) { <option [value]="r.id">{{ r.nombre }}</option> }</select></label>
        <label class="field">Orden<select name="orden" [ngModel]="order()" (ngModelChange)="order.set($event)"><option value="puesto">Por puntaje</option><option value="nombre">Por aula y apellido</option></select></label>
        <button type="button" class="btn attendance-reset" aria-label="Restablecer filtros" title="Restablecer filtros" (click)="resetFilters()"><svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M3 4v6h6M3.5 10a8.5 8.5 0 1 1 1 8"/></svg></button>
      </div>
    </div>
    @if (error()) { <p class="form-error" role="alert">{{ error() }}</p> }
    @if (data(); as d) {
      <section class="surface"><div class="sheet-wrap"><table class="sheet">
        <thead><tr><th class="sheet-index">#</th><th class="sheet-name">Alumno</th><th class="sheet-room">Aula</th>
          @for (m of d.mataderos; track m.id) { <th [attr.title]="m.titulo"><a [routerLink]="['/mataderos', m.id]">{{ date(m.fecha).slice(0, 5) }}</a><small>de {{ n(m.maximo) }}</small></th> }
          <th class="sheet-score">Total</th><th>%</th><th>Rendidos</th></tr></thead>
        <tbody>
          @for (s of list(); track s.alumnoId) {
            <tr class="clickable-row results-student-row" role="link" tabindex="0" [attr.aria-label]="'Ver perfil de ' + s.apellidos + ', ' + s.nombres + ', DNI ' + s.dni" (click)="openStudent($event, s.alumnoId)" (keydown.enter)="openStudent($event, s.alumnoId)"><td class="sheet-index">{{ $index + 1 }}</td><td class="sheet-name"><a [routerLink]="['/alumnos', s.alumnoId]" (click)="$event.stopPropagation()">{{ s.apellidos }}, {{ s.nombres }}</a></td><td class="sheet-room">{{ s.aula }}</td>
              @for (m of d.mataderos; track m.id) { <td>{{ s.notas[m.id] === undefined ? '·' : n(s.notas[m.id]) }}</td> }
              <td class="sheet-score">{{ n(s.total) }}</td><td>{{ percent(s.total, s.maximo) }}</td><td><span class="results-taken-count">{{ s.rendidos }} de {{ s.esperados }}@if (s.noRendidos) { <button type="button" class="results-missing-info" [attr.aria-label]="s.noRendidos + ' matadero(s) no rendido(s)'" [attr.title]="'No rindió ' + s.noRendidos + ' de los ' + s.esperados + ' mataderos que le correspondían'"><svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="12" cy="12" r="9"/><path d="M12 11v5M12 8h.01"/></svg></button> }</span></td></tr>
            } @empty { <tr><td [attr.colspan]="d.mataderos.length + 6" class="empty">No hay notas en esas fechas.</td></tr> }
        </tbody>
      </table></div></section>
      <p class="hint">El porcentaje se calcula sobre el puntaje de los mataderos que el alumno rindió; no castiga las inasistencias. «Rendidos» compara con los mataderos que le tocaban a su aula mientras estaba activo. El icono informa cuántos quedaron sin rendir.</p>
    }
  `,
})
export class ResultsPage {
  readonly auth = inject(Auth);
  private readonly api = inject(Api);
  private readonly ui = inject(Ui);
  private readonly router = inject(Router);
  readonly date = fecha;
  readonly maxDate = today();
  readonly n = num;
  readonly data = signal<Results | null>(null);
  readonly rooms = signal<Room[]>([]);
  readonly query = signal('');
  readonly order = signal('puesto');
  readonly error = signal('');
  readonly filtersOpen = signal(false);
  /** Abre con el mes en curso, como Reportes: un solo día casi siempre sale vacío. */
  from = today().slice(0, 8) + '01';
  to = today();
  appliedFrom = today().slice(0, 8) + '01';
  appliedTo = today();
  room = '';
  private request = 0;
  readonly list = computed(() => {
    const rows = (this.data()?.alumnos ?? []).filter(s => matches(`${s.apellidos} ${s.nombres} ${s.dni}`, this.query().trim()));
    return this.order() === 'puesto' ? [...rows].sort((a, b) => b.total - a.total) : rows;
  });

  constructor() {
    void this.load();
    void this.ui.run(async () => this.rooms.set(await this.api.get<Room[]>('/aulas')));
  }
  percent(total: number, max: number): string { return max ? Math.round(total / max * 100) + '%' : '—'; }
  resetFilters(): void {
    this.query.set(''); this.order.set('puesto'); this.room = '';
    this.from = today().slice(0, 8) + '01'; this.to = today();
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
  openStudent(event: Event, id: string): void {
    if ((event.target as HTMLElement).closest('a,button,input,select')) return;
    void this.router.navigate(['/alumnos', id]);
  }
  async load(): Promise<void> {
    if (!this.from || !this.to) return;
    if (this.from > this.to) { this.error.set('La fecha inicial no puede ser posterior a la fecha final.'); return; }
    const request = ++this.request;
    this.appliedFrom = this.from;
    this.appliedTo = this.to;
    try {
      const data = await this.api.get<Results>('/mataderos/resultados', { desde: this.appliedFrom, hasta: this.appliedTo, aulaId: this.room });
      if (request === this.request) { this.data.set(data); this.error.set(''); }
    } catch (e) { if (request === this.request) { this.error.set(errorText(e)); this.data.set(null); } }
  }
  export(): void {
    void this.ui.run(() => this.api.download('/exportar/resultados', { desde: this.appliedFrom, hasta: this.appliedTo, aulaId: this.room }), 'Archivo descargado');
  }
}
