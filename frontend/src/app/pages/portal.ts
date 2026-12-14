import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Api } from '../core/api';
import { ASSETS } from '../core/assets';
import { Auth } from '../core/auth';
import { fecha, num } from '../core/format';
import { Ui } from '../core/ui';
import { Modal } from '../shared/modal';
import { PasswordForm } from '../shared/password-form';
import { Status } from '../shared/status';

interface Summary {
  academia: string;
  alumno: { nombres: string; apellidos: string; tipoDocumento: string; dni: string; aula: string; ciclo: string | null; condicion: string; carrera: string | null };
  asistencia: Totals;
  ranking: Standing | null;
  esperados: number;
  noRendidos: number;
  claveEsDocumento: boolean;
}
/** Puesto propio; esperados = mataderos cerrados que le tocaban, noRendidos = los que no rindió (solo informativo). */
interface Standing { puesto: number; total: number; promedio: number | null; rendidos: number; esperados: number; noRendidos: number; }
interface Totals { ASISTIO: number; TARDANZA: number; FALTA: number; JUSTIFICADA: number; clases: number; porcentaje: number | null; }
interface Attendance { desde: string; hasta: string; dias: { fecha: string; hora: string | null; estado: string; justificacion: string | null }[]; totales: Totals; }
interface Exam { id: string; fecha: string; titulo: string; nota: number; maximo: number; puesto: number; participantes: number; promedioGeneral: number; }
interface ExamDetail extends Exam {
  cursos: { curso: string; preguntas: number; correctas: number; blancos: number; puntos: number; maximo: number }[];
}
interface Ranking {
  ciclo: string | null;
  yo: Standing | null;
  esperados: number;
  noRendidos: number;
}
type Tab = 'mataderos' | 'asistencia' | 'ranking';

/** Portal del estudiante: solo consulta su asistencia, sus notas y su puesto. No marca asistencia ni cambia datos. */
@Component({
  selector: 'app-portal',
  imports: [FormsModule, Modal, PasswordForm, Status],
  template: `
    <div class="portal">
      <header class="portal-header">
        <div class="portal-brand"><img [src]="assets.logo" alt="" /><div><strong>{{ summary()?.academia ?? auth.me()?.academia }}</strong><span>Portal del estudiante</span></div></div>
        <div class="portal-actions">
          <button type="button" class="btn" (click)="passwordOpen.set(true)">Cambiar contraseña</button>
          <button type="button" class="btn" (click)="auth.logout()">Cerrar sesión</button>
        </div>
      </header>
      <main class="page portal-page">
        @if (summary(); as s) {
          <div class="page-title"><div><p class="eyebrow">Hola</p><h1>{{ s.alumno.nombres }} {{ s.alumno.apellidos }}</h1>
            <p>{{ s.alumno.aula }}@if (s.alumno.ciclo) { · {{ s.alumno.ciclo }} } · {{ s.alumno.condicion }}@if (s.alumno.carrera) { · {{ s.alumno.carrera }} }</p></div></div>
          @if (s.claveEsDocumento) {
            <p class="info-strip" role="status">Tu contraseña sigue siendo tu número de documento. Cualquiera que lo conozca puede entrar a ver tus notas y tu asistencia. <button type="button" class="btn-link" (click)="passwordOpen.set(true)">Cámbiala aquí</button>.</p>
          }
          <div class="stats-grid">
            <div class="stat-card"><span>Asistencia</span><strong>{{ s.asistencia.porcentaje === null ? '—' : s.asistencia.porcentaje + '%' }}</strong><small>{{ s.asistencia.clases }} clases · {{ s.asistencia.FALTA }} faltas · {{ s.asistencia.TARDANZA }} tardanzas</small></div>
            <div class="stat-card"><span>Promedio de mataderos</span><strong>{{ s.ranking?.promedio === null || !s.ranking ? '—' : n(s.ranking.promedio) }}</strong><small>sobre 20 · {{ s.ranking?.rendidos ?? 0 }} rendidos</small>@if (s.noRendidos) { <span class="tag red">No rendiste {{ s.noRendidos }} de {{ s.esperados }}</span> }</div>
            <div class="stat-card"><span>Puesto general</span><strong>{{ s.ranking ? s.ranking.puesto + '°' : '—' }}</strong><small>{{ s.ranking ? 'de ' + s.ranking.total + ' estudiantes' : s.esperados ? 'No rendiste ningún matadero' : 'Aún sin mataderos cerrados' }}</small>@if (s.noRendidos) { <span class="tag red">Faltaste a {{ s.noRendidos }} {{ s.noRendidos === 1 ? 'matadero' : 'mataderos' }}</span> }</div>
            <div class="stat-card"><span>Último matadero</span><strong>{{ last() ? n(last()!.nota) : '—' }}</strong><small>{{ last() ? 'de ' + n(last()!.maximo) + ' · puesto ' + last()!.puesto + ' de ' + last()!.participantes : 'Sin notas todavía' }}</small></div>
          </div>
          <div class="tabs" role="tablist">
            <button type="button" role="tab" [attr.aria-selected]="tab() === 'mataderos'" (click)="tab.set('mataderos')">Mataderos y notas</button>
            <button type="button" role="tab" [attr.aria-selected]="tab() === 'asistencia'" (click)="tab.set('asistencia')">Asistencia</button>
            <button type="button" role="tab" [attr.aria-selected]="tab() === 'ranking'" (click)="tab.set('ranking')">Ranking general</button>
          </div>
          @switch (tab()) {
            @case ('mataderos') {
              <section class="surface"><div class="table-wrap"><table>
                <thead><tr><th>Fecha</th><th>Matadero</th><th>Nota</th><th>Promedio del grupo</th><th>Puesto</th><th></th></tr></thead>
                <tbody>
                  @for (e of exams(); track e.id) {
                    <tr><td>{{ date(e.fecha) }}</td><td>{{ e.titulo }}</td><td [class.down]="e.nota < e.promedioGeneral" [attr.title]="e.nota < e.promedioGeneral ? 'Debajo del promedio del grupo' : null"><b>{{ n(e.nota) }}</b> / {{ n(e.maximo) }}</td>
                      <td>{{ n(e.promedioGeneral) }}</td><td>{{ e.puesto }}° de {{ e.participantes }}</td>
                      <td class="row-actions"><button type="button" class="btn" (click)="openExam(e)">Ver detalle</button></td></tr>
                  } @empty { <tr><td colspan="6" class="empty">Todavía no hay mataderos cerrados con tu nota.</td></tr> }
                </tbody>
              </table></div>
              <p class="table-footer">Solo aparecen los mataderos ya cerrados por la academia.</p></section>
            }
            @case ('asistencia') {
              @if (attendance(); as a) {
                <div class="filter-bar">
                  <label class="field">Desde<input type="date" name="desde" [(ngModel)]="from" (change)="loadAttendance()" /></label>
                  <label class="field">Hasta<input type="date" name="hasta" [(ngModel)]="to" (change)="loadAttendance()" /></label>
                </div>
                <div class="stats-grid">
                  <div class="stat-card"><span>Asistencias</span><strong>{{ a.totales.ASISTIO }}</strong></div>
                  <div class="stat-card"><span>Tardanzas</span><strong>{{ a.totales.TARDANZA }}</strong></div>
                  <div class="stat-card"><span>Faltas</span><strong>{{ a.totales.FALTA }}</strong></div>
                  <div class="stat-card"><span>Justificadas</span><strong>{{ a.totales.JUSTIFICADA }}</strong></div>
                </div>
                <section class="surface"><div class="table-wrap"><table>
                  <thead><tr><th>Fecha</th><th>Hora de llegada</th><th>Estado</th></tr></thead>
                  <tbody>
                    @for (d of a.dias; track d.fecha) { <tr><td>{{ date(d.fecha) }}</td><td>{{ d.hora ?? '—' }}</td><td><app-status [value]="d.estado" />@if (d.justificacion === 'PENDIENTE') { <small> justificación en revisión</small> }</td></tr> }
                    @empty { <tr><td colspan="3" class="empty">Sin clases registradas en estas fechas.</td></tr> }
                  </tbody>
                </table></div></section>
              } @else { <p class="empty">Cargando…</p> }
            }
            @case ('ranking') {
              @if (ranking(); as r) {
                <section class="surface padded">
                  <h2>{{ r.yo ? 'Estás en el puesto ' + r.yo.puesto + ' de ' + r.yo.total : 'Aún no tienes puesto' }}</h2>
                  @if (r.esperados) {
                    <p>Rendiste <b>{{ r.esperados - r.noRendidos }} de {{ r.esperados }}</b> mataderos cerrados que te tocaban.@if (r.noRendidos) { <span class="tag red">No rendiste {{ r.noRendidos }}</span> }</p>
                  }
                  <p>Promedio sobre 20 de los mataderos cerrados que rendiste{{ r.ciclo ? ' en el ciclo ' + r.ciclo : '' }}. Los mataderos que no rendiste no cuentan en el promedio, pero sí se muestran aquí. Si hay empate, va primero quien rindió más mataderos. Solo tú ves tu puesto y tus notas.</p>
                </section>
              } @else { <p class="empty">Cargando…</p> }
            }
          }
        } @else { <p class="empty">Cargando…</p> }
      </main>
    </div>
    @if (exam(); as e) {
      <app-modal [title]="e.titulo" [wide]="true" (closed)="exam.set(null)">
        <p>{{ date(e.fecha) }} · Nota <b>{{ n(e.nota) }}</b> de {{ n(e.maximo) }} · Puesto {{ e.puesto }}° de {{ e.participantes }} · Promedio del grupo {{ n(e.promedioGeneral) }}</p>
        <h3>Por curso</h3>
        <div class="table-wrap"><table>
          <thead><tr><th>Curso</th><th>Preguntas</th><th>Correctas</th><th>Incorrectas</th><th>En blanco</th><th>Puntos</th></tr></thead>
          <tbody>@for (c of e.cursos; track c.curso) { <tr><td>{{ c.curso }}</td><td>{{ c.preguntas }}</td><td>{{ c.correctas }}</td><td>{{ c.preguntas - c.correctas - c.blancos }}</td><td>{{ c.blancos }}</td><td>{{ n(c.puntos) }} / {{ n(c.maximo) }}</td></tr> }</tbody>
        </table></div>
      </app-modal>
    }
    @if (passwordOpen()) {
      <app-modal title="Cambiar mi contraseña" (closed)="passwordOpen.set(false)">
        <app-password-form (done)="passwordOpen.set(false); passwordChanged()" />
      </app-modal>
    }
  `,
})
export class PortalPage {
  readonly auth = inject(Auth);
  readonly ui = inject(Ui);
  private readonly api = inject(Api);
  readonly assets = ASSETS;
  readonly date = fecha;
  readonly n = num;
  readonly tab = signal<Tab>('mataderos');
  readonly summary = signal<Summary | null>(null);
  readonly exams = signal<Exam[]>([]);
  readonly attendance = signal<Attendance | null>(null);
  readonly ranking = signal<Ranking | null>(null);
  readonly exam = signal<ExamDetail | null>(null);
  readonly passwordOpen = signal(false);
  readonly last = computed(() => this.exams()[0] ?? null);
  from = '';
  to = '';

  constructor() { void this.load(); }
  async load(): Promise<void> {
    await this.ui.run(async () => {
      const [summary, exams, ranking] = await Promise.all([
        this.api.get<Summary>('/portal/resumen'), this.api.get<Exam[]>('/portal/mataderos'), this.api.get<Ranking>('/portal/ranking')]);
      this.summary.set(summary);
      this.exams.set(exams);
      this.ranking.set(ranking);
    });
    await this.loadAttendance();
  }
  async loadAttendance(): Promise<void> {
    await this.ui.run(async () => {
      const a = await this.api.get<Attendance>('/portal/asistencia', { desde: this.from, hasta: this.to });
      this.attendance.set(a);
      this.from = a.desde;
      this.to = a.hasta;
    });
  }
  passwordChanged(): void {
    this.ui.notify('Contraseña actualizada');
    const s = this.summary();
    if (s) this.summary.set({ ...s, claveEsDocumento: false });
  }
  async openExam(e: Exam): Promise<void> {
    await this.ui.run(async () => this.exam.set(await this.api.get<ExamDetail>('/portal/mataderos/' + e.id)));
  }
}
