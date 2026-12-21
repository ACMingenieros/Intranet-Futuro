import { Component, inject, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { Api, errorText } from '../core/api';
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
        @if (auth.can('PANEL') || auth.can('EXPORTAR_TODO')) {
          <div class="title-actions">
            @if (auth.can('PANEL')) { <a class="btn btn-primary" routerLink="/marcar">Marcar asistencia</a> }
            @if (auth.can('EXPORTAR_TODO')) { <button type="button" class="btn" [disabled]="exporting()" (click)="exportAll()">{{ exporting() ? 'Exportando…' : 'Exportar todo' }}</button> }
          </div>
        }
      </div>
      @if (!auth.can('AULAS_VER')) { <p class="info-strip">Usa el menú para entrar a lo que tu rol permite.</p> }
      @else {
      @if (!d.aulas.length) {
        <div class="info-strip">
          @if (auth.can('AULAS_GESTIONAR')) { Para empezar: <a routerLink="/aulas">crea las aulas</a>, luego <a routerLink="/alumnos">registra o importa a los alumnos</a> y <a routerLink="/usuarios">crea los usuarios auxiliares</a>. Para probar sin datos reales usa <a routerLink="/configuracion">Configuración → datos de ejemplo</a>. }
          @else { Todavía no hay aulas disponibles para tu usuario. }
        </div>
      }
      <div class="stats-grid">
        <article class="stat-card"><span>Alumnos activos</span><strong>{{ total(d, 'alumnos') }}</strong><small>{{ d.aulas.length }} aula(s)</small></article>
        <article class="stat-card"><span>Marcaron hoy</span><strong>{{ total(d, 'asistidos') + total(d, 'tardanzas') }}</strong><small>{{ total(d, 'tardanzas') }} con tardanza</small></article>
        <article class="stat-card"><span>Justificaciones pendientes</span><strong>{{ d.justificacionesPendientes }}</strong><small><a class="dashboard-link" routerLink="/justificaciones">Revisar</a></small></article>
        @if (d.deuda) {
          <article class="stat-card"><span>Deuda vencida</span><strong>{{ cash(d.deuda.monto) }}</strong><small>{{ d.deuda.alumnos }} alumno(s) · cobrado este mes {{ cash(d.cobradoMes) }}</small></article>
        } @else {
          <article class="stat-card"><span>Sin marcar hoy</span><strong>{{ total(d, 'alumnos') - total(d, 'asistidos') - total(d, 'tardanzas') }}</strong></article>
        }
      </div>
      <section class="surface">
        <div class="section-heading"><div><h2>Asistencia de hoy por aula</h2></div></div>
        <div class="table-wrap"><table class="home-attendance-table">
          <thead><tr><th>Aula</th><th>Entrada</th><th>Alumnos</th><th>Asistidos</th><th>Tardanzas</th><th>Sin marcar</th></tr></thead>
          <tbody>
            @for (a of d.aulas; track a.id) { <tr class="clickable-row" (click)="openAttendance($event, a.id)"><td><a [routerLink]="'/asistencia'" [queryParams]="{ aula: a.id }" (click)="$event.stopPropagation()">{{ a.nombre }}</a></td><td>{{ a.horaEntrada }}</td><td>{{ a.alumnos }}</td><td>{{ a.asistidos }}</td><td>{{ a.tardanzas }}</td><td>{{ a.alumnos - a.asistidos - a.tardanzas }}</td></tr> }
            @empty { <tr><td colspan="6" class="empty">Sin aulas</td></tr> }
          </tbody>
        </table></div>
      </section>
      }
      @if (d.mataderosAbiertos) {
        <section class="surface">
          <div class="section-heading"><div><h2>Mataderos abiertos</h2></div><a class="btn" routerLink="/mataderos">Ver todos</a></div>
          <div class="table-wrap"><table>
            <thead><tr><th>Matadero</th><th>Fecha</th></tr></thead>
            <tbody>
              @for (m of d.mataderosAbiertos; track m.id) { <tr class="clickable-row" (click)="openMatadero($event, m.id)"><td><a [routerLink]="['/mataderos', m.id]" (click)="$event.stopPropagation()">{{ m.titulo }}</a></td><td>{{ date(m.fecha) }}</td></tr> }
              @empty { <tr><td colspan="2" class="empty">No hay mataderos abiertos.</td></tr> }
            </tbody>
          </table></div>
        </section>
      }
    } @else if (loadError()) {
      <section class="home-state home-state-error" role="alert">
        <h2>No se pudo cargar Inicio</h2>
        <p>{{ loadError() }}</p>
        <button type="button" class="btn btn-primary" (click)="loadHome()">Reintentar</button>
      </section>
    } @else {
      <p class="home-state" role="status" aria-live="polite">Cargando el resumen de hoy…</p>
    }
  `,
})
export class HomePage {
  readonly auth = inject(Auth);
  readonly data = signal<Home | null>(null);
  readonly loadError = signal('');
  readonly exporting = signal(false);
  readonly date = fecha;
  readonly long = fechaLarga;
  readonly cash = money;
  private readonly api = inject(Api);
  private readonly ui = inject(Ui);
  private readonly router = inject(Router);

  constructor() {
    void this.loadHome();
  }
  async loadHome(): Promise<void> {
    this.data.set(null);
    this.loadError.set('');
    try { this.data.set(await this.api.get<Home>('/inicio')); }
    catch (error) { this.loadError.set(errorText(error)); }
  }
  openAttendance(event: MouseEvent, aulaId: string): void {
    const target = event.target;
    if (target instanceof Element && target.closest('a, button, input, select, textarea')) return;
    void this.router.navigate(['/asistencia'], { queryParams: { aula: aulaId } });
  }
  openMatadero(event: MouseEvent, id: string): void {
    const target = event.target;
    if (target instanceof Element && target.closest('a, button, input, select, textarea')) return;
    void this.router.navigate(['/mataderos', id]);
  }
  total(d: Home, key: 'alumnos' | 'asistidos' | 'tardanzas'): number { return d.aulas.reduce((sum, a) => sum + a[key], 0); }
  async exportAll(): Promise<void> {
    this.exporting.set(true);
    try { await this.ui.run(() => this.api.download('/exportar/todo'), 'Datos exportados'); }
    finally { this.exporting.set(false); }
  }
}
