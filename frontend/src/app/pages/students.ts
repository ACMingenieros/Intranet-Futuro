import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { Api } from '../core/api';
import { Auth } from '../core/auth';
import { CONDITIONS, matches } from '../core/format';
import { Student, StudentAccess } from '../core/models';
import { Ui } from '../core/ui';
import { Status } from '../shared/status';
import { StudentForm } from '../shared/student-form';
import { StudentImport } from '../shared/student-import';

const PAGE = 100;

@Component({
  selector: 'app-students',
  imports: [FormsModule, RouterLink, Status, StudentForm, StudentImport],
  template: `
    <div class="page-title"><div><h1>Estudiantes</h1><p>{{ filtered().length }} de {{ students().length }}</p></div>
      <div class="title-actions">
        @if (auth.can('REPORTES')) { <button type="button" class="btn" (click)="export()">Exportar</button> }
        @if (auth.can('ALUMNOS_ACCESO')) { <button type="button" class="btn" (click)="missingAccess()" title="Crea el acceso al portal para quienes aún no lo tienen">Accesos pendientes</button> }
        @if (auth.can('ALUMNOS_GESTIONAR')) { <button type="button" class="btn" (click)="importing.set(true)">Importar</button><button type="button" class="btn btn-primary" (click)="creating.set(true)">Nuevo estudiante</button> }
      </div>
    </div>
    <div class="filter-bar">
      <label class="field">Buscar<input type="search" name="q" [ngModel]="query()" (ngModelChange)="query.set($event); limit.set(page)" placeholder="Nombre, DNI o carrera" /></label>
      <label class="field">Aula<select name="aula" [ngModel]="room()" (ngModelChange)="room.set($event)"><option value="">Todas</option>@for (r of rooms(); track r) { <option [value]="r">{{ r }}</option> }</select></label>
      <label class="field">Condición<select name="condicion" [ngModel]="condition()" (ngModelChange)="condition.set($event)"><option value="">Todas</option>@for (c of conditions; track c) { <option [value]="c">{{ c }}</option> }</select></label>
      <label class="field">Estado<select name="estado" [ngModel]="state()" (ngModelChange)="state.set($event)"><option value="">Todos</option><option value="ACTIVA">Activa</option><option value="PENDIENTE">Pendiente</option><option value="RETIRADA">Retirada</option></select></label>
    </div>
    <section class="surface"><div class="table-wrap"><table>
      <thead><tr><th>Alumno</th><th>Documento</th><th>Aula</th><th>Condición</th><th>Carrera</th><th>Teléfono</th><th>Estado</th></tr></thead>
      <tbody>
        @for (s of filtered().slice(0, limit()); track s.id) {
          <tr><td><a [routerLink]="['/alumnos', s.id]">{{ s.apellidos }}, {{ s.nombres }}</a></td><td>{{ s.dni }}</td><td>{{ s.aula }}</td><td>{{ s.condicion }}</td><td>{{ s.carrera ?? '—' }}</td><td>{{ s.telefono ?? '—' }}</td><td><app-status [value]="s.estado" /></td></tr>
        } @empty { <tr><td colspan="7" class="empty">{{ loading() ? 'Cargando…' : 'No hay estudiantes con esos filtros.' }}</td></tr> }
      </tbody>
    </table></div>
    @if (filtered().length > limit()) { <button type="button" class="btn btn-block" (click)="limit.set(limit() + page)">Mostrar más</button> }
    </section>
    @if (creating()) { <app-student-form (closed)="creating.set(false)" (saved)="created($event)" /> }
    @if (importing()) { <app-student-import (closed)="importing.set(false)" (imported)="importing.set(false); load()" /> }
  `,
})
export class StudentsPage {
  readonly auth = inject(Auth);
  private readonly api = inject(Api);
  private readonly ui = inject(Ui);
  private readonly router = inject(Router);
  conditions: string[] = CONDITIONS;
  readonly conditionsReady = this.api.get<string[]>('/condiciones').then(list => (this.conditions = list)).catch(() => undefined);
  readonly page = PAGE;
  readonly students = signal<Student[]>([]);
  readonly loading = signal(true);
  readonly query = signal('');
  readonly room = signal('');
  readonly condition = signal('');
  readonly state = signal('');
  readonly limit = signal(PAGE);
  readonly creating = signal(false);
  readonly importing = signal(false);
  readonly rooms = computed(() => [...new Set(this.students().map(s => s.aula))].sort());
  readonly filtered = computed(() => this.students().filter(s =>
    (!this.room() || s.aula === this.room()) && (!this.condition() || s.condicion === this.condition())
    && (!this.state() || s.estado === this.state())
    && matches(`${s.apellidos} ${s.nombres} ${s.dni} ${s.carrera ?? ''}`, this.query().trim())));

  constructor() { void this.load(); }
  async load(): Promise<void> {
    await this.ui.run(async () => this.students.set(await this.api.get<Student[]>('/alumnos')));
    this.loading.set(false);
  }
  created(id: string): void { this.creating.set(false); void this.router.navigate(['/alumnos', id]); }
  async missingAccess(): Promise<void> {
    if (await this.ui.ask('Accesos al portal', 'Se creará el acceso al portal para cada estudiante no retirado que todavía no lo tenga. Su usuario y su contraseña serán su número de documento.', { label: 'Crear accesos' }) === null) return;
    await this.ui.run(async () => {
      const list = await this.api.post<StudentAccess[]>('/alumnos/accesos');
      this.ui.notify(list.length ? `Accesos creados: ${list.length}. Entran con su documento como usuario y contraseña.` : 'Todos los estudiantes ya tienen acceso');
    });
  }
  export(): void { void this.ui.run(() => this.api.download('/exportar/alumnos'), 'Archivo descargado'); }
}
