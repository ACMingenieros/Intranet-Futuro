import { Component, computed, inject, input, model, OnInit, signal } from '@angular/core';
import { Api, errorText } from '../core/api';
import { matches } from '../core/format';
import { Student } from '../core/models';
import { Modal } from './modal';

/** Student search and selection in a dedicated searchable dialog. */
@Component({
  selector: 'app-student-picker',
  imports: [Modal],
  template: `
    <div class="field student-picker-field"><span>{{ label() }}</span>
      <button type="button" class="student-picker-trigger" (click)="openPicker()">
        @if (chosen().length) { <span><strong>{{ multiple() ? chosen().length + ' estudiante(s) seleccionados' : chosen()[0].apellidos + ', ' + chosen()[0].nombres }}</strong><small>{{ multiple() ? 'Toca para revisar la selección' : chosen()[0].dni + ' · ' + chosen()[0].aula }}</small></span> }
        @else { <span>Seleccionar {{ multiple() ? 'estudiantes' : 'estudiante' }}</span> }
        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="m9 18 6-6-6-6"/></svg>
      </button>
      @if (multiple() && chosen().length) { <div class="chips student-picker-chips">@for (s of chosen(); track s.id) { <button type="button" class="chip" (click)="remove(s.id)" [attr.aria-label]="'Quitar ' + s.apellidos + ', ' + s.nombres">{{ s.apellidos }}, {{ s.nombres }} <b aria-hidden="true">×</b></button> }</div> }
    </div>
    @if (picking()) {
      <app-modal [title]="multiple() ? 'Seleccionar estudiantes' : 'Seleccionar estudiante'" [wide]="true" (closed)="closePicker()">
        <div class="student-picker-filters">
          <label class="field grow">Buscar<input type="search" [value]="query()" (input)="query.set($any($event.target).value)" placeholder="Nombre o DNI" autocomplete="off" /></label>
          <label class="field">Aula<select [value]="room()" (change)="room.set($any($event.target).value)"><option value="">Todas las aulas</option>@for (name of rooms(); track name) { <option [value]="name">{{ name }}</option> }</select></label>
        </div>
        @if (multiple()) { <p class="hint student-picker-selection-hint">Seleccionados: {{ draft().length }}. Puedes elegir a todos los hijos del apoderado antes de confirmar.</p> }
        @if (error()) { <p class="form-error" role="alert">{{ error() }}</p> }
        <div class="student-modal-list">
          @for (s of found(); track s.id) {
            <button type="button" class="student-modal-row" [class.selected]="draft().includes(s.id)" [attr.aria-pressed]="draft().includes(s.id)" (click)="toggle(s)">
              <span class="student-picker-option"><strong>{{ s.apellidos }}, {{ s.nombres }}</strong><small>{{ s.dni }} · {{ s.aula }}</small></span><span class="student-picker-check" aria-hidden="true">{{ draft().includes(s.id) ? '✓' : (multiple() ? '+' : '›') }}</span>
            </button>
          } @empty { <p class="empty">{{ loading() ? 'Cargando estudiantes…' : 'No hay coincidencias.' }}</p> }
        </div>
        <div class="form-actions student-picker-actions">
          <button type="button" class="btn" (click)="closePicker()">{{ multiple() ? 'Cancelar' : 'Cerrar' }}</button>
          @if (multiple()) { <button type="button" class="btn btn-primary" (click)="applySelection()">Usar selección ({{ draft().length }})</button> }
        </div>
      </app-modal>
    }
  `,
})
export class StudentPicker implements OnInit {
  private readonly api = inject(Api);
  readonly label = input('Estudiante');
  readonly multiple = input(false);
  readonly selected = model<string[]>([]);
  readonly query = signal('');
  readonly room = signal('');
  readonly error = signal('');
  readonly loading = signal(true);
  readonly picking = signal(false);
  readonly draft = signal<string[]>([]);
  readonly students = signal<Student[]>([]);
  readonly rooms = computed(() => [...new Set(this.students().map(s => s.aula).filter(Boolean))].sort());
  readonly chosen = computed(() => this.students().filter(s => this.selected().includes(s.id)));
  readonly found = computed(() => this.students().filter(s => (!this.room() || s.aula === this.room())
    && matches(`${s.apellidos} ${s.nombres} ${s.dni}`, this.query().trim())));

  async ngOnInit(): Promise<void> {
    try { this.students.set(await this.api.get<Student[]>('/alumnos')); }
    catch (e) { this.error.set(errorText(e)); }
    finally { this.loading.set(false); }
  }
  openPicker(): void { this.draft.set([...this.selected()]); this.query.set(''); this.room.set(''); this.picking.set(true); }
  closePicker(): void { this.draft.set([...this.selected()]); this.picking.set(false); }
  toggle(student: Student): void {
    if (this.draft().includes(student.id)) this.draft.update(ids => ids.filter(id => id !== student.id));
    else if (this.multiple()) this.draft.update(ids => [...ids, student.id]);
    else { this.selected.set([student.id]); this.picking.set(false); }
  }
  applySelection(): void { this.selected.set([...this.draft()]); this.picking.set(false); }
  remove(id: string): void { this.selected.set(this.selected().filter(x => x !== id)); }
}
