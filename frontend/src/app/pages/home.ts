import { Component, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Api } from '../core/api';
import { Auth } from '../core/auth';
import { fecha, fechaLarga, money } from '../core/format';
import { Ui } from '../core/ui';

interface Home {
  fecha: string;
  aulas: { id: string; nombre: string; horaEntrada: string; alumnos: number; asistidos: number; tardanzas: number }[];
  justificacionesPendientes: number;
  deuda?: { alumnos: number; monto: number };
  cobradoMes?: number;
  mataderosAbiertos?: { id: string; fecha: string; titulo: string }[];
}

@Component({
  selector: 'app-home',
  imports: [RouterLink],
  template: `
    @if (data(); as d) {
      <div class="page-title"><div><h1>Hola, {{ auth.me()?.nombre }}</h1><p class="capital">{{ long(d.fecha) }}</p></div>
        @if (auth.can('PANEL')) { <div class="title-actions"><a class="btn btn-primary" routerLink="/marcar">Marcar asistencia</a></div> }
      </div>
      @if (!d.aulas.length) {
        <div class="info-strip">
          @if (auth.can('AULAS_GESTIONAR')) { Para empezar: <a routerLink="/aulas">crea las aulas</a>, luego <a routerLink="/alumnos">registra o importa a los alumnos</a> y <a routerLink="/usuarios">crea los usuarios auxiliares</a>. Para probar sin datos reales usa <a routerLink="/configuracion">Configuración → datos de ejemplo</a>. }
          @else { Todavía no hay aulas disponibles para tu usuario. }
        </div>
      }
      <div class="stats-grid">
        <article class="stat-card"><span>Alumnos activos</span><strong>{{ total(d, 'alumnos') }}</strong><small>{{ d.aulas.length }} aula(s)</small></article>
        <article class="stat-card"><span>Marcaron hoy</span><strong>{{ total(d, 'asistidos') + total(d, 'tardanzas') }}</strong><small>{{ total(d, 'tardanzas') }} con tardanza</small></article>
        <article class="stat-card"><span>Justificaciones pendientes</span><strong>{{ d.justificacionesPendientes }}</strong><small><a routerLink="/justificaciones">Revisar</a></small></article>
        @if (d.deuda) {
          <article class="stat-card"><span>Deuda vencida</span><strong>{{ cash(d.deuda.monto) }}</strong><small>{{ d.deuda.alumnos }} alumno(s) · cobrado este mes {{ cash(d.cobradoMes) }}</small></article>
        } @else {
          <article class="stat-card"><span>Sin marcar hoy</span><strong>{{ total(d, 'alumnos') - total(d, 'asistidos') - total(d, 'tardanzas') }}</strong></article>
        }
      </div>
      <section class="surface">
        <div class="section-heading"><div><h2>Asistencia de hoy por aula</h2></div></div>
        <div class="table-wrap"><table>
          <thead><tr><th>Aula</th><th>Entrada</th><th>Alumnos</th><th>Asistidos</th><th>Tardanzas</th><th>Sin marcar</th></tr></thead>
          <tbody>
            @for (a of d.aulas; track a.id) { <tr><td><a [routerLink]="'/asistencia'" [queryParams]="{ aula: a.id }">{{ a.nombre }}</a></td><td>{{ a.horaEntrada }}</td><td>{{ a.alumnos }}</td><td>{{ a.asistidos }}</td><td>{{ a.tardanzas }}</td><td>{{ a.alumnos - a.asistidos - a.tardanzas }}</td></tr> }
            @empty { <tr><td colspan="6" class="empty">Sin aulas</td></tr> }
          </tbody>
        </table></div>
      </section>
      @if (d.mataderosAbiertos) {
        <section class="surface">
          <div class="section-heading"><div><h2>Mataderos abiertos</h2></div><a class="btn" routerLink="/mataderos">Ver todos</a></div>
          @for (m of d.mataderosAbiertos; track m.id) { <div class="entry row"><a [routerLink]="['/mataderos', m.id]">{{ m.titulo }}</a><span class="hint">{{ date(m.fecha) }}</span></div> }
          @empty { <div class="entry empty">No hay mataderos abiertos.</div> }
        </section>
      }
    } @else { <p class="empty">Cargando…</p> }
  `,
})
export class HomePage {
  readonly auth = inject(Auth);
  readonly data = signal<Home | null>(null);
  readonly date = fecha;
  readonly long = fechaLarga;
  readonly cash = money;

  constructor() {
    const api = inject(Api), ui = inject(Ui);
    void ui.run(async () => this.data.set(await api.get<Home>('/inicio')));
  }
  total(d: Home, key: 'alumnos' | 'asistidos' | 'tardanzas'): number { return d.aulas.reduce((sum, a) => sum + a[key], 0); }
}
