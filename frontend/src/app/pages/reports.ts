import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Api, errorText } from '../core/api';
import { Auth } from '../core/auth';
import { money, today } from '../core/format';
import { Charge, Results, SummaryRow } from '../core/models';

@Component({
  selector: 'app-reports',
  imports: [FormsModule],
  template: `
    <div class="page-title"><div><h1>Reportes</h1></div></div>
    <div class="filter-bar">
      <label class="field">Desde<input type="date" name="desde" [(ngModel)]="from" (change)="load()" /></label>
      <label class="field">Hasta<input type="date" name="hasta" [(ngModel)]="to" (change)="load()" /></label>
    </div>
    @if (error()) { <p class="form-error" role="alert">{{ error() }}</p> }
    @if (auth.can('ASISTENCIA_VER')) {
      <section class="surface"><div class="section-heading"><div><h2>Asistencia por aula</h2><p>Puntual y tardanza sobre el total de días esperados.</p></div></div>
        <div class="table-wrap"><table><thead><tr><th>Aula</th><th>Asistidos</th><th>Tardanzas</th><th>Faltas</th><th>Justificadas</th><th>Presencia</th></tr></thead><tbody>
          @for (a of byRoom(); track a.aula) { <tr><td>{{ a.aula }}</td><td>{{ a.on }}</td><td>{{ a.late }}</td><td>{{ a.missed }}</td><td>{{ a.excused }}</td><td><div class="bar-line"><div class="bar-track"><i [style.width.%]="a.rate ?? 0"></i></div><span>{{ a.rate === null ? '—' : a.rate + '%' }}</span></div></td></tr> }
          @empty { <tr><td colspan="6" class="empty">Sin datos en esas fechas.</td></tr> }
        </tbody></table></div></section>
    }
    @if (auth.can('PAGOS_VER')) {
      <section class="surface"><div class="section-heading"><div><h2>Cuotas por mes de vencimiento</h2><p>Cuánto se cobró de lo que venció cada mes (últimos 12 meses con cuotas). No es la caja del mes.</p></div></div>
        <div class="table-wrap"><table><thead><tr><th>Mes</th><th>Emitido</th><th>Cobrado</th><th>Pendiente</th><th>Avance</th></tr></thead><tbody>
          @for (m of byMonth(); track m.month) { <tr><td>{{ m.month }}</td><td>{{ cash(m.total) }}</td><td>{{ cash(m.paid) }}</td><td>{{ cash(m.total - m.paid) }}</td><td><div class="bar-line"><div class="bar-track"><i [style.width.%]="m.rate"></i></div><span>{{ m.rate }}%</span></div></td></tr> }
          @empty { <tr><td colspan="5" class="empty">Todavía no hay cuotas.</td></tr> }
        </tbody></table></div></section>
    }
    @if (auth.can('MATADERO_VER')) {
      <section class="surface"><div class="section-heading"><div><h2>Mataderos por aula</h2><p>Promedio de puntos obtenidos sobre los posibles, entre quienes rindieron.</p></div></div>
        <div class="table-wrap"><table><thead><tr><th>Aula</th><th>Alumnos que rindieron</th><th>Hojas</th><th>Rendimiento</th></tr></thead><tbody>
          @for (a of scores(); track a.aula) { <tr><td>{{ a.aula }}</td><td>{{ a.students }}</td><td>{{ a.sheets }}</td><td><div class="bar-line"><div class="bar-track"><i [style.width.%]="a.rate"></i></div><span>{{ a.rate }}%</span></div></td></tr> }
          @empty { <tr><td colspan="4" class="empty">Sin mataderos en esas fechas.</td></tr> }
        </tbody></table></div></section>
    }
  `,
})
export class ReportsPage {
  readonly auth = inject(Auth);
  private readonly api = inject(Api);
  readonly cash = money;
  readonly attendance = signal<SummaryRow[]>([]);
  readonly charges = signal<Charge[]>([]);
  readonly results = signal<Results | null>(null);
  readonly error = signal('');
  from = today().slice(0, 8) + '01';
  to = today();

  readonly byRoom = computed(() => [...group(this.attendance(), r => r.aula)].map(([aula, rows]) => {
    const sum = (k: 'asistencias' | 'tardanzas' | 'faltas' | 'justificadas') => rows.reduce((s, r) => s + r[k], 0);
    const on = sum('asistencias'), late = sum('tardanzas'), missed = sum('faltas'), excused = sum('justificadas');
    const expected = on + late + missed + excused;
    return { aula, on, late, missed, excused, rate: expected ? Math.round((on + late) / expected * 100) : null };
  }));
  readonly byMonth = computed(() => [...group(this.charges().filter(c => c.estado !== 'ANULADO' && c.vence <= today()), c => c.vence.slice(0, 7))]
    .sort(([a], [b]) => b.localeCompare(a)).slice(0, 12).map(([month, rows]) => {
      const total = rows.reduce((s, c) => s + c.monto, 0), paid = rows.reduce((s, c) => s + c.pagado, 0);
      return { month: month.slice(5) + '/' + month.slice(0, 4), total, paid, rate: total ? Math.round(paid / total * 100) : 0 };
    }));
  readonly scores = computed(() => [...group(this.results()?.alumnos ?? [], s => s.aula)].map(([aula, rows]) => {
    const total = rows.reduce((s, r) => s + r.total, 0), max = rows.reduce((s, r) => s + r.maximo, 0);
    return { aula, students: rows.filter(r => r.rendidos > 0).length, sheets: rows.reduce((s, r) => s + r.rendidos, 0), rate: max ? Math.round(total / max * 100) : 0 };
  }));

  constructor() { void this.load(); }
  async load(): Promise<void> {
    this.error.set('');
    const range = { desde: this.from, hasta: this.to };
    try {
      await Promise.all([
        this.auth.can('ASISTENCIA_VER') && this.api.get<SummaryRow[]>('/asistencia/resumen', range).then(r => this.attendance.set(r)),
        this.auth.can('PAGOS_VER') && this.api.get<Charge[]>('/pagos').then(r => this.charges.set(r)),
        this.auth.can('MATADERO_VER') && this.api.get<Results>('/mataderos/resultados', range).then(r => this.results.set(r)),
      ]);
    } catch (e) { this.error.set(errorText(e)); this.attendance.set([]); this.results.set(null); }
  }
}

function group<T>(rows: T[], key: (row: T) => string): Map<string, T[]> {
  const out = new Map<string, T[]>();
  for (const row of rows) {
    const k = key(row);
    const list = out.get(k);
    if (list) list.push(row); else out.set(k, [row]);
  }
  return out;
}
