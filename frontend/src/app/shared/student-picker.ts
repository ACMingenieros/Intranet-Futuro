import { Component, computed, inject, input, model, OnInit, signal } from '@angular/core';
import { Api, errorText } from '../core/api';
import { matches } from '../core/format';
import { Student } from '../core/models';

/** Busca alumnos por nombre o DNI y permite elegir uno o varios. */
@Component({
  selector: 'app-student-picker',
  template: `
    <label class="field">{{ label() }}
      <input type="search" placeholder="Escribe nombre o DNI" [value]="query()" (input)="query.set($any($event.target).value)" />
    </label>
    @if (error()) { <p class="form-error">{{ error() }}</p> }
    @if (chosen().length) {
      <div class="chips">@for (s of chosen(); track s.id) { <button type="button" class="chip" (click)="toggle(s.id)" [attr.aria-label]="'Quitar ' + s.apellidos">{{ s.apellidos }}, {{ s.nombres }} <b aria-hidden="true">×</b></button> }</div>
    }
    @if (query().trim()) {
      <div class="picker-list">
        @for (s of found(); track s.id) {
          <button type="button" [class.selected]="selected().includes(s.id)" (click)="toggle(s.id)"><span>{{ s.apellidos }}, {{ s.nombres }}</span><small>{{ s.dni }} · {{ s.aula }}</small></button>
        } @empty { <p class="empty">Sin coincidencias</p> }
      </div>
    }
  `,
})
export class StudentPicker implements OnInit {
  private readonly api = inject(Api);
  readonly label = input('Alumno');
  readonly multiple = input(false);
  readonly selected = model<string[]>([]);
  readonly query = signal('');
  readonly error = signal('');
  readonly students = signal<Student[]>([]);
  readonly chosen = computed(() => this.students().filter(s => this.selected().includes(s.id)));
  readonly found = computed(() => this.students()
    .filter(s => matches(`${s.apellidos} ${s.nombres} ${s.dni}`, this.query().trim())).slice(0, 8));

  async ngOnInit(): Promise<void> {
    try { this.students.set(await this.api.get<Student[]>('/alumnos')); } catch (e) { this.error.set(errorText(e)); }
  }
  toggle(id: string): void {
    if (this.selected().includes(id)) this.selected.set(this.selected().filter(x => x !== id));
    else {
      this.selected.set(this.multiple() ? [...this.selected(), id] : [id]);
      this.query.set('');
    }
  }
}
