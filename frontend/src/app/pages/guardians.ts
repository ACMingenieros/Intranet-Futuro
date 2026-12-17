import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Api, errorText } from '../core/api';
import { matches, RELATIONSHIPS } from '../core/format';
import { Guardian } from '../core/models';
import { Ui } from '../core/ui';
import { Modal } from '../shared/modal';
import { StudentPicker } from '../shared/student-picker';
import { GuardianImport } from '../shared/guardian-import';

@Component({
  selector: 'app-guardians',
  imports: [FormsModule, RouterLink, Modal, StudentPicker, GuardianImport],
  template: `
    <div class="page-title"><div><h1>Apoderados</h1><p>{{ rows().length }} registrado(s)</p></div>
      <div class="title-actions"><button type="button" class="btn" (click)="export()">Exportar</button><button type="button" class="btn" (click)="importing.set(true)">Importar Excel</button><button type="button" class="btn btn-primary" (click)="open(null)">Nuevo apoderado</button></div>
    </div>
    <div class="filter-bar attendance-filters guardian-filters">
      <label class="field grow">Buscar<input type="search" name="q" [ngModel]="query()" (ngModelChange)="query.set($event)" placeholder="Apoderado, hijo o teléfono" /></label>
      <button type="button" class="btn attendance-reset" aria-label="Limpiar búsqueda" title="Limpiar búsqueda" (click)="query.set('')"><svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M3 4v6h6M3.5 10a8.5 8.5 0 1 1 1 8"/></svg></button>
    </div>
    <section class="surface"><div class="table-wrap"><table>
      <thead><tr><th>Apoderado</th><th>Parentesco</th><th>Teléfono</th><th>Alumnos a cargo</th><th></th></tr></thead>
      <tbody>
        @for (g of filtered(); track g.id) {
          <tr><td>{{ g.apellidos }}, {{ g.nombres }}<small class="block">{{ g.dni ?? 'sin DNI' }}</small></td><td>{{ g.parentesco }}</td><td>{{ g.telefono ?? '—' }}</td>
            <td>@for (s of g.alumnos; track s.id) { <a class="block" [routerLink]="['/alumnos', s.id]">{{ s.apellidos }}, {{ s.nombres }}</a> } @empty { — }</td>
            <td class="row-actions"><button type="button" class="btn" (click)="open(g)">Editar</button><button type="button" class="btn" (click)="remove(g)">Eliminar</button></td></tr>
        } @empty { <tr><td colspan="5" class="empty">No hay apoderados.</td></tr> }
      </tbody>
    </table></div></section>
    @if (editing()) {
      <app-modal [title]="current ? 'Editar apoderado' : 'Nuevo apoderado'" [wide]="true" (closed)="editing.set(false)">
        <form class="form guardian-form" (ngSubmit)="save()">
          <section class="guardian-form-section"><div class="guardian-form-heading"><div><h3>Datos del apoderado</h3><p>Información de contacto y parentesco.</p></div></div>
            <div class="guardian-form-grid"><label class="field">Nombres<input name="nombres" [(ngModel)]="form.nombres" maxlength="100" autocomplete="given-name" required /></label><label class="field">Apellidos<input name="apellidos" [(ngModel)]="form.apellidos" maxlength="100" autocomplete="family-name" required /></label><label class="field">DNI <small>(opcional)</small><input name="dni" [(ngModel)]="form.dni" maxlength="8" inputmode="numeric" /></label><label class="field">Teléfono<input name="telefono" [(ngModel)]="form.telefono" maxlength="20" inputmode="tel" autocomplete="tel" /></label><label class="field">Parentesco<select name="parentesco" [(ngModel)]="form.parentesco">@for (p of relationships; track p) { <option [value]="p">{{ p }}</option> }</select></label></div>
          </section>
          <section class="guardian-form-section"><div class="guardian-form-heading"><div><h3>Hijos vinculados</h3><p>Busca por nombre o DNI y selecciona uno o varios estudiantes.</p></div></div><app-student-picker label="Estudiantes" [multiple]="true" [(selected)]="form.alumnoIds" /></section>
          @if (error()) { <p class="form-error" role="alert">{{ error() }}</p> }
          <div class="form-actions"><button type="button" class="btn" (click)="editing.set(false)">Cancelar</button><button type="submit" class="btn btn-primary">Guardar</button></div>
        </form>
      </app-modal>
    }
    @if (importing()) { <app-guardian-import (closed)="importing.set(false)" (imported)="importing.set(false); load()" /> }
  `,
})
export class GuardiansPage {
  private readonly api = inject(Api);
  private readonly ui = inject(Ui);
  readonly relationships = RELATIONSHIPS;
  readonly rows = signal<Guardian[]>([]);
  readonly query = signal('');
  readonly editing = signal(false);
  readonly importing = signal(false);
  readonly error = signal('');
  readonly filtered = computed(() => this.rows().filter(g => matches(
    `${g.apellidos} ${g.nombres} ${g.dni ?? ''} ${g.telefono ?? ''} ${g.alumnos.map(s => s.apellidos + ' ' + s.nombres).join(' ')}`, this.query().trim())));
  current: Guardian | null = null;
  form = this.blank();

  constructor() { void this.load(); }
  private blank() { return { dni: '', nombres: '', apellidos: '', telefono: '', parentesco: 'Madre', alumnoIds: [] as string[] }; }
  async load(): Promise<void> { await this.ui.run(async () => this.rows.set(await this.api.get<Guardian[]>('/apoderados'))); }
  open(g: Guardian | null): void {
    this.current = g;
    this.form = g ? { dni: g.dni ?? '', nombres: g.nombres, apellidos: g.apellidos, telefono: g.telefono ?? '', parentesco: g.parentesco, alumnoIds: g.alumnos.map(s => s.id) } : this.blank();
    this.error.set('');
    this.editing.set(true);
  }
  async save(): Promise<void> {
    try {
      if (this.current) await this.api.put('/apoderados/' + this.current.id, this.form);
      else await this.api.post('/apoderados', this.form);
      this.editing.set(false);
      this.ui.notify('Apoderado guardado');
      await this.load();
    } catch (e) { this.error.set(errorText(e)); }
  }
  async remove(g: Guardian): Promise<void> {
    if (await this.ui.ask('Eliminar apoderado', `${g.apellidos}, ${g.nombres}`, { label: 'Eliminar', danger: true }) === null) return;
    await this.ui.run(() => this.api.delete('/apoderados/' + g.id), 'Apoderado eliminado');
    await this.load();
  }
  export(): void { void this.ui.run(() => this.api.download('/exportar/apoderados'), 'Archivo descargado'); }
}
