import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Api, errorText } from '../core/api';
import { Auth } from '../core/auth';
import { fecha, num } from '../core/format';
import { Course, ExamItem } from '../core/models';
import { Ui } from '../core/ui';
import { Modal } from '../shared/modal';
import { Status } from '../shared/status';

@Component({
  selector: 'app-exams',
  imports: [FormsModule, RouterLink, Modal, Status],
  template: `
    <div class="page-title"><div><h1>Mataderos</h1><p>{{ auth.can('MATADERO_GESTIONAR') ? 'Crea las preguntas, registra las alternativas marcadas y el sistema calcula la nota.' : 'Registra las alternativas que marcó cada alumno.' }}</p></div>
      @if (auth.can('MATADERO_GESTIONAR')) { <div class="title-actions"><button type="button" class="btn" (click)="openCourses()">Cursos</button><a class="btn btn-primary" routerLink="/mataderos/nuevo">Nuevo matadero</a></div> }
    </div>
    <div class="filter-bar">
      <label class="field">Desde<input type="date" name="desde" [(ngModel)]="from" (change)="load()" /></label>
      <label class="field">Hasta<input type="date" name="hasta" [(ngModel)]="to" (change)="load()" /></label>
    </div>
    <section class="surface"><div class="table-wrap"><table>
      <thead><tr><th>Fecha</th><th>Matadero</th><th>Cursos</th><th>Aulas</th><th>Preguntas</th><th>Puntaje</th><th>Hojas</th><th>Estado</th></tr></thead>
      <tbody>
        @for (m of rows(); track m.id) {
          <tr><td>{{ date(m.fecha) }}</td><td><a [routerLink]="['/mataderos', m.id]">{{ m.titulo }}</a></td><td>{{ m.cursos }}</td><td>{{ m.aulas ?? 'Todas' }}</td><td>{{ m.preguntas }}</td><td>{{ n(m.maximo) }}</td><td>{{ m.hojas }}</td><td><app-status [value]="m.estado" /></td></tr>
        } @empty { <tr><td colspan="8" class="empty">{{ loading() ? 'Cargando…' : 'No hay mataderos en esas fechas.' }}</td></tr> }
      </tbody>
    </table></div></section>
    @if (coursesOpen()) {
      <app-modal title="Cursos" (closed)="coursesOpen.set(false)">
        <form class="form inline-form" (ngSubmit)="add()"><label class="field">Nuevo curso<input name="nuevo" [(ngModel)]="newCourse" maxlength="80" /></label><button type="submit" class="btn btn-primary">Agregar</button></form>
        @if (error()) { <p class="form-error" role="alert">{{ error() }}</p> }
        <ul class="plain-list">
          @for (c of courses(); track c.id) {
            <li><input class="cell-input wide" [attr.aria-label]="'Nombre del curso ' + c.nombre" [value]="c.nombre" (change)="rename(c, $any($event.target).value)" maxlength="80" />
              <button type="button" class="btn" (click)="toggle(c)">{{ c.activo ? 'Desactivar' : 'Activar' }}</button></li>
          }
        </ul>
        <p class="hint">Un curso desactivado ya no aparece al crear preguntas; los mataderos anteriores lo conservan.</p>
      </app-modal>
    }
  `,
})
export class ExamsPage {
  readonly auth = inject(Auth);
  private readonly api = inject(Api);
  private readonly ui = inject(Ui);
  readonly date = fecha;
  readonly n = num;
  readonly rows = signal<ExamItem[]>([]);
  readonly courses = signal<Course[]>([]);
  readonly coursesOpen = signal(false);
  readonly loading = signal(true);
  readonly error = signal('');
  from = '';
  to = '';
  newCourse = '';

  constructor() { void this.load(); }
  async load(): Promise<void> {
    await this.ui.run(async () => this.rows.set(await this.api.get<ExamItem[]>('/mataderos', { desde: this.from, hasta: this.to })));
    this.loading.set(false);
  }
  async openCourses(): Promise<void> { this.error.set(''); this.coursesOpen.set(true); await this.loadCourses(); }
  private async loadCourses(): Promise<void> { await this.ui.run(async () => this.courses.set(await this.api.get<Course[]>('/cursos'))); }
  private async change(action: () => Promise<unknown>): Promise<void> {
    this.error.set('');
    try { await action(); } catch (e) { this.error.set(errorText(e)); }
    await this.loadCourses();
  }
  add(): void {
    if (!this.newCourse.trim()) return;
    void this.change(async () => { await this.api.post('/cursos', { nombre: this.newCourse, activo: true }); this.newCourse = ''; });
  }
  rename(c: Course, nombre: string): void { void this.change(() => this.api.put('/cursos/' + c.id, { nombre, activo: c.activo })); }
  toggle(c: Course): void { void this.change(() => this.api.put('/cursos/' + c.id, { nombre: c.nombre, activo: !c.activo })); }
}
