import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Api, errorText } from '../core/api';
import { Auth } from '../core/auth';
import { fecha, today } from '../core/format';
import { Justification } from '../core/models';
import { Ui } from '../core/ui';
import { Modal } from '../shared/modal';
import { Status } from '../shared/status';
import { StudentPicker } from '../shared/student-picker';

@Component({
  selector: 'app-justifications',
  imports: [FormsModule, RouterLink, Modal, Status, StudentPicker],
  template: `
    <div class="page-title"><div><h1>Justificaciones</h1><p>{{ pending() }} pendiente(s)</p></div>
      @if (auth.can('JUSTIFICACION_CREAR')) { <div class="title-actions"><button type="button" class="btn btn-primary" (click)="open()">Nueva justificación</button></div> }
    </div>
    <section class="surface"><div class="table-wrap"><table>
      <thead><tr><th>Fecha</th><th>Alumno</th><th>Motivo</th><th>Registrada por</th><th>Estado</th><th></th></tr></thead>
      <tbody>
        @for (j of rows(); track j.id) {
          <tr><td>{{ date(j.fecha) }}</td><td><a [routerLink]="['/alumnos', j.alumnoId]">{{ j.apellidos }}, {{ j.nombres }}</a><small class="block">{{ j.aula }}</small></td><td class="wrap">{{ j.motivo }}</td><td>{{ j.creadoPor ?? '—' }}</td>
            <td><app-status [value]="j.estado" />@if (j.resueltoPor) { <small class="block">por {{ j.resueltoPor }}</small> }</td>
            <td class="row-actions">@if (j.estado === 'PENDIENTE' && auth.can('JUSTIFICACION_RESOLVER')) { <button type="button" class="btn btn-primary" (click)="resolve(j, true)">Aprobar</button><button type="button" class="btn" (click)="resolve(j, false)">Rechazar</button> }</td></tr>
        } @empty { <tr><td colspan="6" class="empty">No hay justificaciones.</td></tr> }
      </tbody>
    </table></div></section>
    @if (creating()) {
      <app-modal title="Nueva justificación" (closed)="creating.set(false)">
        <form class="form" (ngSubmit)="save()">
          <app-student-picker [(selected)]="selected" />
          <label class="field">Fecha de la inasistencia<input type="date" name="fecha" [(ngModel)]="day" required /></label>
          <label class="field">Motivo<input name="motivo" [(ngModel)]="reason" maxlength="300" required autocomplete="off" /></label>
          @if (error()) { <p class="form-error" role="alert">{{ error() }}</p> }
          <div class="form-actions"><button type="button" class="btn" (click)="creating.set(false)">Cancelar</button><button type="submit" class="btn btn-primary">Registrar</button></div>
        </form>
      </app-modal>
    }
  `,
})
export class JustificationsPage {
  readonly auth = inject(Auth);
  private readonly api = inject(Api);
  private readonly ui = inject(Ui);
  readonly date = fecha;
  readonly rows = signal<Justification[]>([]);
  readonly pending = computed(() => this.rows().filter(r => r.estado === 'PENDIENTE').length);
  readonly creating = signal(false);
  readonly error = signal('');
  selected: string[] = [];
  day = today();
  reason = '';

  constructor() { void this.load(); }
  async load(): Promise<void> {
    await this.ui.run(async () => this.rows.set(await this.api.get<Justification[]>('/justificaciones')));
  }
  open(): void { this.selected = []; this.day = today(); this.reason = ''; this.error.set(''); this.creating.set(true); }
  async save(): Promise<void> {
    if (!this.selected.length) return this.error.set('Elige un alumno.');
    if (!this.reason.trim()) return this.error.set('Escribe el motivo.');
    try {
      await this.api.post('/justificaciones', { alumnoId: this.selected[0], fecha: this.day, motivo: this.reason });
      this.creating.set(false);
      this.ui.notify('Justificación registrada');
      await this.load();
    } catch (e) { this.error.set(errorText(e)); }
  }
  async resolve(j: Justification, approve: boolean): Promise<void> {
    const verb = approve ? 'Aprobar' : 'Rechazar';
    if (await this.ui.ask(`${verb} justificación`, `${j.apellidos}, ${j.nombres} · ${fecha(j.fecha)}: ${j.motivo}`, { label: verb, danger: !approve }) === null) return;
    await this.ui.run(() => this.api.post(`/justificaciones/${j.id}/resolver`, { aprobar: approve }), 'Justificación resuelta');
    await this.load();
  }
}
