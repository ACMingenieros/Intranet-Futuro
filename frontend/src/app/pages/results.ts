import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Api, errorText } from '../core/api';
import { Auth } from '../core/auth';
import { addDays, fecha, matches, num, today } from '../core/format';
import { Results, Room } from '../core/models';
import { Ui } from '../core/ui';

@Component({
  selector: 'app-results',
  imports: [FormsModule, RouterLink],
  template: `
    <div class="page-title"><div><h1>Resultados</h1><p>{{ auth.can('MATADERO_GESTIONAR') ? 'Incluye mataderos abiertos y cerrados.' : 'Solo mataderos cerrados.' }}</p></div>
      <div class="title-actions"><button type="button" class="btn" (click)="export()">Exportar a Excel</button></div>
    </div>
    <div class="filter-bar">
      <label class="field">Desde<input type="date" name="desde" [(ngModel)]="from" (change)="load()" /></label>
      <label class="field">Hasta<input type="date" name="hasta" [(ngModel)]="to" (change)="load()" /></label>
      <label class="field">Aula<select name="aula" [(ngModel)]="room" (change)="load()"><option value="">{{ auth.can('TODAS_LAS_AULAS') ? 'Todas' : 'Mis aulas' }}</option>@for (r of rooms(); track r.id) { <option [value]="r.id">{{ r.nombre }}</option> }</select></label>
      <label class="field">Buscar<input type="search" name="q" [ngModel]="query()" (ngModelChange)="query.set($event)" /></label>
      <label class="field">Orden<select name="orden" [ngModel]="order()" (ngModelChange)="order.set($event)"><option value="puesto">Por puntaje</option><option value="nombre">Por aula y apellido</option></select></label>
    </div>
    @if (error()) { <p class="form-error" role="alert">{{ error() }}</p> }
    @if (data(); as d) {
      <section class="surface"><div class="sheet-wrap"><table class="sheet">
        <thead><tr><th class="sheet-index">#</th><th class="sheet-name">Alumno</th><th class="sheet-room">Aula</th>
          @for (m of d.mataderos; track m.id) { <th [attr.title]="m.titulo"><a [routerLink]="['/mataderos', m.id]">{{ date(m.fecha).slice(0, 5) }}</a><small>de {{ n(m.maximo) }}</small></th> }
          <th class="sheet-score">Total</th><th>%</th><th>Rendidos</th></tr></thead>
        <tbody>
          @for (s of list(); track s.alumnoId) {
            <tr><td class="sheet-index">{{ $index + 1 }}</td><td class="sheet-name"><a [routerLink]="['/alumnos', s.alumnoId]">{{ s.apellidos }}, {{ s.nombres }}</a></td><td class="sheet-room">{{ s.aula }}</td>
              @for (m of d.mataderos; track m.id) { <td>{{ s.notas[m.id] === undefined ? '·' : n(s.notas[m.id]) }}</td> }
              <td class="sheet-score">{{ n(s.total) }}</td><td>{{ percent(s.total, s.maximo) }}</td><td>{{ s.rendidos }} de {{ s.esperados }}@if (s.noRendidos) { <span class="tag red" [attr.title]="'No rindió ' + s.noRendidos + ' de los ' + s.esperados + ' mataderos que le tocaban'">−{{ s.noRendidos }}</span> }</td></tr>
          } @empty { <tr><td [attr.colspan]="d.mataderos.length + 6" class="empty">No hay notas en esas fechas.</td></tr> }
        </tbody>
      </table></div></section>
      <p class="hint">El porcentaje se calcula sobre el puntaje de los mataderos que el alumno rindió; no castiga las inasistencias. «Rendidos» compara con los mataderos que le tocaban a su aula mientras estaba activo; la marca roja indica cuántos no rindió.</p>
    }
  `,
})
export class ResultsPage {
  readonly auth = inject(Auth);
  private readonly api = inject(Api);
  private readonly ui = inject(Ui);
  readonly date = fecha;
  readonly n = num;
  readonly data = signal<Results | null>(null);
  readonly rooms = signal<Room[]>([]);
  readonly query = signal('');
  readonly order = signal('puesto');
  readonly error = signal('');
  from = addDays(today(), -30);
  to = today();
  room = '';
  readonly list = computed(() => {
    const rows = (this.data()?.alumnos ?? []).filter(s => matches(`${s.apellidos} ${s.nombres} ${s.dni}`, this.query().trim()));
    return this.order() === 'puesto' ? [...rows].sort((a, b) => b.total - a.total) : rows;
  });

  constructor() {
    void this.load();
    void this.ui.run(async () => this.rooms.set(await this.api.get<Room[]>('/aulas')));
  }
  percent(total: number, max: number): string { return max ? Math.round(total / max * 100) + '%' : '—'; }
  async load(): Promise<void> {
    try {
      this.data.set(await this.api.get<Results>('/mataderos/resultados', { desde: this.from, hasta: this.to, aulaId: this.room }));
      this.error.set('');
    } catch (e) { this.error.set(errorText(e)); this.data.set(null); }
  }
  export(): void {
    void this.ui.run(() => this.api.download('/exportar/resultados', { desde: this.from, hasta: this.to, aulaId: this.room }), 'Archivo descargado');
  }
}
