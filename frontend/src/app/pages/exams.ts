import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { Api, errorText } from '../core/api';
import { Auth } from '../core/auth';
import { fecha, matches, num, today } from '../core/format';
import { Course, ExamItem, Room } from '../core/models';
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
    <div class="filter-bar attendance-filters exam-filters">
      <label class="field grow">Buscar<input type="search" name="q" [(ngModel)]="query" (ngModelChange)="page.set(0)" placeholder="Matadero, curso o aula" /></label>
      <button type="button" class="btn attendance-filter-toggle" aria-controls="exam-filter-options" [attr.aria-expanded]="filtersOpen()" (click)="filtersOpen.set(!filtersOpen())">
        <span>Filtros</span><svg class="attendance-filter-chevron" [class.open]="filtersOpen()" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="m6 9 6 6 6-6"/></svg>
      </button>
      <div id="exam-filter-options" class="attendance-filter-options" [class.open]="filtersOpen()">
        <label class="field">Desde<input type="date" name="desde" [(ngModel)]="from" (change)="load()" /></label>
        <label class="field">Hasta<input type="date" name="hasta" [min]="from" [(ngModel)]="to" (change)="load()" /></label>
        <label class="field">Aula<select name="aula" [(ngModel)]="room" (change)="load()"><option value="">{{ auth.can('TODAS_LAS_AULAS') ? 'Todas las aulas' : 'Mis aulas' }}</option>@for (r of rooms(); track r.id) { <option [value]="r.id">{{ r.nombre }}</option> }</select></label>
        <label class="field">Estado<select name="estado" [(ngModel)]="state" (change)="load()"><option value="">Todos</option><option value="ABIERTO">Abierto</option><option value="CERRADO">Cerrado</option></select></label>
        <button type="button" class="btn attendance-reset" aria-label="Restablecer filtros" title="Restablecer filtros" (click)="resetFilters()"><svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M3 4v6h6M3.5 10a8.5 8.5 0 1 1 1 8"/></svg></button>
      </div>
    </div>
    @if (error()) { <p class="form-error" role="alert">{{ error() }}</p> }
    <section class="surface"><div class="table-wrap"><table>
      <thead><tr><th>Fecha</th><th>Matadero</th><th>Cursos</th><th>Aulas</th><th>Preguntas</th><th>Puntaje</th><th>Hojas</th><th>Estado</th></tr></thead>
      <tbody>
        @for (m of visibleRows(); track m.id) {
          <tr class="clickable-row" role="link" tabindex="0" (click)="openMatadero($event, m.id)" (keydown.enter)="openMatadero($event, m.id)"><td>{{ date(m.fecha) }}</td><td><a [routerLink]="['/mataderos', m.id]" (click)="$event.stopPropagation()">{{ m.titulo }}</a></td><td>{{ m.cursos }}</td><td>{{ m.aulas ?? 'Todas' }}</td><td>{{ m.preguntas }}</td><td>{{ n(m.maximo) }}</td><td>{{ m.hojas }}</td><td><app-status [value]="m.estado" /></td></tr>
        } @empty { <tr><td colspan="8" class="empty">{{ loading() ? 'Cargando…' : 'No hay mataderos para esos filtros.' }}</td></tr> }
      </tbody>
    </table></div></section>
    @if (totalPages() > 1) { <nav class="pager attendance-pager" aria-label="Paginación de mataderos"><button type="button" class="btn" [disabled]="page() === 0" (click)="page.update(p => p - 1)">Anterior</button><span aria-live="polite">Página {{ page() + 1 }} de {{ totalPages() }}</span><button type="button" class="btn" [disabled]="page() + 1 >= totalPages()" (click)="page.update(p => p + 1)">Siguiente</button></nav> }
    @if (coursesOpen()) {
      <app-modal title="Cursos" (closed)="coursesOpen.set(false)">
        <form class="form inline-form" (ngSubmit)="add()"><label class="field">Nuevo curso<input name="nuevo" [(ngModel)]="newCourse" maxlength="80" /></label><button type="submit" class="btn btn-primary">Agregar</button></form>
        @if (error()) { <p class="form-error" role="alert">{{ error() }}</p> }
        <ul class="plain-list">@for (c of courses(); track c.id) { <li><input class="cell-input wide" [attr.aria-label]="'Nombre del curso ' + c.nombre" [value]="c.nombre" (change)="rename(c, $any($event.target).value)" maxlength="80" /><button type="button" class="btn" (click)="toggle(c)">{{ c.activo ? 'Desactivar' : 'Activar' }}</button></li> }</ul>
        <p class="hint">Un curso desactivado ya no aparece al crear preguntas; los mataderos anteriores lo conservan.</p>
      </app-modal>
    }
  `,
})
export class ExamsPage {
  readonly auth = inject(Auth);
  private readonly api = inject(Api);
  private readonly ui = inject(Ui);
  private readonly router = inject(Router);
  readonly date = fecha;
  readonly n = num;
  readonly rows = signal<ExamItem[]>([]);
  readonly rooms = signal<Room[]>([]);
  readonly courses = signal<Course[]>([]);
  readonly coursesOpen = signal(false);
  readonly filtersOpen = signal(false);
  readonly loading = signal(true);
  readonly error = signal('');
  readonly page = signal(0);
  readonly pageSize = 12;
  from = '';
  to = '';
  room = '';
  state = '';
  query = '';
  newCourse = '';

  constructor() { void this.load(); void this.loadRooms(); }
  visibleRows(): ExamItem[] {
    const filtered = this.rows().filter(m => matches(`${m.titulo} ${m.cursos} ${m.aulas ?? ''}`, this.query));
    return filtered.slice(this.page() * this.pageSize, (this.page() + 1) * this.pageSize);
  }
  totalPages(): number { return Math.ceil(this.rows().filter(m => matches(`${m.titulo} ${m.cursos} ${m.aulas ?? ''}`, this.query)).length / this.pageSize); }
  async load(): Promise<void> {
    this.loading.set(true);
    await this.ui.run(async () => this.rows.set(await this.api.get<ExamItem[]>('/mataderos', { desde: this.from, hasta: this.to, aulaId: this.room, estado: this.state })));
    this.page.set(0);
    this.loading.set(false);
  }
  private async loadRooms(): Promise<void> {
    await this.ui.run(async () => this.rooms.set(await this.api.get<Room[]>('/aulas')));
  }
  resetFilters(): void { this.query = ''; this.from = ''; this.to = ''; this.room = ''; this.state = ''; this.page.set(0); void this.load(); }
  openMatadero(event: Event, id: string): void { if ((event.target as HTMLElement).closest('a,button,select,input')) return; void this.router.navigate(['/mataderos', id]); }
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
