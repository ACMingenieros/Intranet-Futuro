import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Api } from '../core/api';
import { Auth } from '../core/auth';
import { Room } from '../core/models';
import { Ui } from '../core/ui';

export interface Slot { id: string; aulaId: string; aula: string; diaSemana: number; horaInicio: string; horaFin: string; curso: string; }
export const DIAS = ['Lunes', 'Martes', 'Miércoles', 'Jueves', 'Viernes', 'Sábado', 'Domingo'];

/** Horarios por aula. Con HORARIOS_GESTIONAR se pueden agregar y quitar bloques; los demás solo leen. */
@Component({
  selector: 'app-schedules',
  imports: [FormsModule],
  template: `
    <div class="page-title"><div><h1>Horarios</h1><p>Qué curso se dicta en cada aula y a qué hora. La lista de cada día se cierra cuando termina el último bloque.</p></div></div>
    <section class="surface padded narrow-card">
      <label class="field">Aula<select name="aula" [ngModel]="roomId()" (ngModelChange)="roomId.set($event); void load()">
        <option value="">Todas</option>@for (r of rooms(); track r.id) { <option [value]="r.id">{{ r.nombre }}</option> }
      </select></label>
    </section>
    <section class="surface">
      <div class="table-wrap"><table>
        <thead><tr><th>Aula</th><th>Día</th><th>Desde</th><th>Hasta</th><th>Curso</th>@if (manage()) { <th></th> }</tr></thead>
        <tbody>
          @for (s of slots(); track s.id) {
            <tr><td>{{ s.aula }}</td><td>{{ dia(s.diaSemana) }}</td><td>{{ s.horaInicio }}</td><td>{{ s.horaFin }}</td><td>{{ s.curso }}</td>
              @if (manage()) { <td class="row-actions"><button type="button" class="btn" (click)="remove(s)">Eliminar</button></td> }
            </tr>
          } @empty { <tr><td [attr.colspan]="manage() ? 6 : 5" class="empty">No hay horarios cargados.</td></tr> }
        </tbody>
      </table></div>
    </section>
    @if (manage()) {
      <section class="surface padded narrow-card">
        <h2>Agregar horario</h2>
        <form class="form" (ngSubmit)="add()">
          <label class="field">Aula<select name="aulaNueva" [(ngModel)]="form.aulaId" required>@for (r of rooms(); track r.id) { <option [value]="r.id">{{ r.nombre }}</option> }</select></label>
          <label class="field">Día<select name="dia" [(ngModel)]="form.diaSemana">@for (d of dias; track $index) { <option [value]="$index + 1">{{ d }}</option> }</select></label>
          <label class="field">Hora de inicio<input type="time" name="inicio" [(ngModel)]="form.horaInicio" required /></label>
          <label class="field">Hora de fin<input type="time" name="fin" [(ngModel)]="form.horaFin" required /></label>
          <label class="field">Curso<input name="curso" [(ngModel)]="form.curso" maxlength="120" required /></label>
          <div class="form-actions"><button type="submit" class="btn btn-primary" [disabled]="busy()">Agregar horario</button></div>
        </form>
      </section>
    }
  `,
})
export class SchedulesPage implements OnInit {
  private readonly api = inject(Api);
  private readonly auth = inject(Auth);
  private readonly ui = inject(Ui);
  readonly dias = DIAS;
  readonly manage = computed(() => this.auth.can('HORARIOS_GESTIONAR'));
  readonly rooms = signal<Room[]>([]);
  readonly roomId = signal('');
  readonly slots = signal<Slot[]>([]);
  readonly busy = signal(false);
  form = { aulaId: '', diaSemana: 1, horaInicio: '', horaFin: '', curso: '' };

  ngOnInit(): void { void this.load(); }

  dia(n: number): string { return DIAS[n - 1] ?? ''; }

  async load(): Promise<void> {
    try {
      if (!this.rooms().length) this.rooms.set(await this.api.get<Room[]>('/aulas'));
      this.slots.set(await this.api.get<Slot[]>('/horarios', { aulaId: this.roomId() }));
      if (!this.form.aulaId && this.rooms().length) this.form.aulaId = this.rooms()[0].id;
    } catch (e) {
      this.ui.error(e);
    }
  }

  async add(): Promise<void> {
    this.busy.set(true);
    const ok = await this.ui.run(() => this.api.post('/horarios', {
      aulaId: this.form.aulaId, diaSemana: Number(this.form.diaSemana),
      horaInicio: this.form.horaInicio, horaFin: this.form.horaFin, curso: this.form.curso,
    }), 'Horario agregado');
    this.busy.set(false);
    if (ok) {
      this.form.horaInicio = '';
      this.form.horaFin = '';
      this.form.curso = '';
      await this.load();
    }
  }

  async remove(slot: Slot): Promise<void> {
    if ((await this.ui.ask('Eliminar horario', `Se quitará «${slot.curso}» de ${slot.aula}, ${this.dia(slot.diaSemana)} de ${slot.horaInicio} a ${slot.horaFin}.`, { danger: true })) === null) return;
    if (await this.ui.run(() => this.api.delete('/horarios/' + slot.id), 'Horario eliminado')) await this.load();
  }
}
