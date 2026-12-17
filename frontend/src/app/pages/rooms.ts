import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Api, errorText } from '../core/api';
import { Auth } from '../core/auth';
import { fecha, today } from '../core/format';
import { Cycle, Room } from '../core/models';
import { Ui } from '../core/ui';
import { Modal } from '../shared/modal';
import { addMinutes } from './panel';

@Component({
  selector: 'app-rooms',
  imports: [FormsModule, Modal],
  template: `
    <div class="page-title"><div><h1>Aulas y ciclos</h1><p>El nombre del aula debe decir turno y ubicación. La hora de entrada decide quién llega tarde.</p></div>
      <div class="title-actions">@if (tab() === 'aulas') { <button type="button" class="btn btn-primary" (click)="openRoom(null)">Nueva aula</button> } @else { <button type="button" class="btn btn-primary" (click)="openCycle(null)">Nuevo ciclo</button> }</div>
    </div>
    <div class="tabs rooms-tabs" role="tablist" aria-label="Organización académica">
      <button type="button" role="tab" id="rooms-tab-aulas" aria-controls="rooms-panel-aulas" [attr.aria-selected]="tab() === 'aulas'" (click)="tab.set('aulas')">Aulas <span class="rooms-tab-count">{{ rooms().length }}</span></button>
      <button type="button" role="tab" id="rooms-tab-ciclos" aria-controls="rooms-panel-ciclos" [attr.aria-selected]="tab() === 'ciclos'" (click)="tab.set('ciclos')">Ciclos <span class="rooms-tab-count">{{ cycles().length }}</span></button>
    </div>
    @if (tab() === 'aulas') {
    <section class="surface" role="tabpanel" id="rooms-panel-aulas" aria-labelledby="rooms-tab-aulas"><div class="section-heading"><div><h2>Aulas</h2></div></div><div class="table-wrap"><table>
      <thead><tr><th>Aula</th><th>Ciclo</th><th>Entrada</th><th>Puntual hasta</th><th>Alumnos activos</th><th>Estado</th><th></th></tr></thead>
      <tbody>
        @for (r of rooms(); track r.id) {
          <tr [class.muted]="!r.activa"><td>{{ r.nombre }}</td><td>{{ r.ciclo ?? '—' }}</td><td>{{ r.horaEntrada }}</td><td>{{ limit(r) }}</td><td>{{ r.alumnos }}</td><td><span class="tag" [class.green]="r.activa">{{ r.activa ? 'Activa' : 'Inactiva' }}</span></td>
            <td class="row-actions"><button type="button" class="btn" (click)="openRoom(r)">Editar</button><button type="button" class="btn" (click)="removeRoom(r)">Eliminar</button></td></tr>
        } @empty { <tr><td colspan="7" class="empty">Todavía no hay aulas.</td></tr> }
      </tbody>
    </table></div></section>
    } @else {
    <section class="surface" role="tabpanel" id="rooms-panel-ciclos" aria-labelledby="rooms-tab-ciclos"><div class="section-heading"><div><h2>Ciclos</h2></div></div><div class="table-wrap"><table>
      <thead><tr><th>Ciclo</th><th>Inicio</th><th>Fin</th><th>Aulas</th><th>Estado</th><th></th></tr></thead>
      <tbody>
        @for (c of cycles(); track c.id) {
          <tr [class.muted]="!c.activo"><td>{{ c.nombre }}</td><td>{{ date(c.inicio) }}</td><td>{{ date(c.fin) }}</td><td>{{ c.aulas }}</td><td><span class="tag" [class.green]="c.activo">{{ c.activo ? 'Activo' : 'Inactivo' }}</span></td>
            <td class="row-actions"><button type="button" class="btn" (click)="openCycle(c)">Editar</button><button type="button" class="btn" (click)="removeCycle(c)">Eliminar</button></td></tr>
        } @empty { <tr><td colspan="6" class="empty">Todavía no hay ciclos. Son opcionales.</td></tr> }
      </tbody>
    </table></div></section>
    }
    @if (roomOpen()) {
      <app-modal [title]="roomId ? 'Editar aula' : 'Nueva aula'" (closed)="roomOpen.set(false)">
        <form class="form" (ngSubmit)="saveRoom()">
          <label class="field">Nombre<input name="nombre" [(ngModel)]="room.nombre" maxlength="80" required placeholder="Ej. Mañana A - Local Centro" /></label>
          <label class="field">Ciclo<select name="ciclo" [(ngModel)]="room.cicloId"><option value="">Sin ciclo</option>@for (c of cycles(); track c.id) { <option [value]="c.id">{{ c.nombre }}</option> }</select></label>
          <div class="form-row"><label class="field">Hora de entrada<input type="time" name="hora" [(ngModel)]="room.horaEntrada" required /></label><label class="field">Tolerancia (minutos)<input type="number" name="tolerancia" [(ngModel)]="room.toleranciaMin" min="0" max="180" required /></label></div>
          <label class="check"><input type="checkbox" name="activa" [(ngModel)]="room.activa" /> Aula activa</label>
          @if (error()) { <p class="form-error" role="alert">{{ error() }}</p> }
          <div class="form-actions"><button type="button" class="btn" (click)="roomOpen.set(false)">Cancelar</button><button type="submit" class="btn btn-primary">Guardar</button></div>
        </form>
      </app-modal>
    }
    @if (cycleOpen()) {
      <app-modal [title]="cycleId ? 'Editar ciclo' : 'Nuevo ciclo'" (closed)="cycleOpen.set(false)">
        <form class="form" (ngSubmit)="saveCycle()">
          <label class="field">Nombre<input name="nombre" [(ngModel)]="cycle.nombre" maxlength="80" required /></label>
          <div class="form-row"><label class="field">Inicio<input type="date" name="inicio" [(ngModel)]="cycle.inicio" required /></label><label class="field">Fin<input type="date" name="fin" [(ngModel)]="cycle.fin" required /></label></div>
          <label class="check"><input type="checkbox" name="activo" [(ngModel)]="cycle.activo" /> Ciclo activo</label>
          @if (error()) { <p class="form-error" role="alert">{{ error() }}</p> }
          <div class="form-actions"><button type="button" class="btn" (click)="cycleOpen.set(false)">Cancelar</button><button type="submit" class="btn btn-primary">Guardar</button></div>
        </form>
      </app-modal>
    }
  `,
})
export class RoomsPage {
  private readonly api = inject(Api);
  private readonly ui = inject(Ui);
  private readonly auth = inject(Auth);
  readonly date = fecha;
  readonly rooms = signal<Room[]>([]);
  readonly cycles = signal<Cycle[]>([]);
  readonly roomOpen = signal(false);
  readonly cycleOpen = signal(false);
  readonly tab = signal<'aulas' | 'ciclos'>('aulas');
  readonly error = signal('');
  roomId = ''; cycleId = '';
  room = { nombre: '', cicloId: '', horaEntrada: '08:00', toleranciaMin: 10, activa: true };
  cycle = { nombre: '', inicio: today(), fin: today(), activo: true };

  constructor() { void this.load(); }
  limit(r: Room): string { return addMinutes(r.horaEntrada, r.toleranciaMin); }
  async load(): Promise<void> {
    await this.ui.run(async () => {
      const [rooms, cycles] = await Promise.all([this.api.get<Room[]>('/aulas'), this.api.get<Cycle[]>('/ciclos')]);
      this.rooms.set(rooms);
      this.cycles.set(cycles);
    });
  }
  private async changed(message: string): Promise<void> {
    this.ui.notify(message);
    await Promise.all([this.load(), this.ui.run(() => this.auth.loadMe())]);
  }
  openRoom(r: Room | null): void {
    this.tab.set('aulas');
    this.roomId = r?.id ?? '';
    this.room = r ? { nombre: r.nombre, cicloId: r.cicloId ?? '', horaEntrada: r.horaEntrada, toleranciaMin: r.toleranciaMin, activa: r.activa }
      : { nombre: '', cicloId: this.cycles().find(c => c.activo)?.id ?? '', horaEntrada: '08:00', toleranciaMin: 10, activa: true };
    this.error.set('');
    this.roomOpen.set(true);
  }
  openCycle(c: Cycle | null): void {
    this.tab.set('ciclos');
    this.cycleId = c?.id ?? '';
    this.cycle = c ? { nombre: c.nombre, inicio: c.inicio, fin: c.fin, activo: c.activo } : { nombre: '', inicio: today(), fin: today(), activo: true };
    this.error.set('');
    this.cycleOpen.set(true);
  }
  async saveRoom(): Promise<void> {
    const body = { ...this.room, cicloId: this.room.cicloId || null, horaEntrada: this.room.horaEntrada || null };
    try {
      if (this.roomId) await this.api.put('/aulas/' + this.roomId, body); else await this.api.post('/aulas', body);
      this.roomOpen.set(false);
      await this.changed('Aula guardada');
    } catch (e) { this.error.set(errorText(e)); }
  }
  async saveCycle(): Promise<void> {
    try {
      if (this.cycleId) await this.api.put('/ciclos/' + this.cycleId, this.cycle); else await this.api.post('/ciclos', this.cycle);
      this.cycleOpen.set(false);
      await this.changed('Ciclo guardado');
    } catch (e) { this.error.set(errorText(e)); }
  }
  async removeRoom(r: Room): Promise<void> {
    if (await this.ui.ask('Eliminar aula', `«${r.nombre}». Solo se puede si nunca tuvo alumnos ni registros; si no, desactívala.`, { label: 'Eliminar', danger: true }) === null) return;
    if (await this.ui.run(() => this.api.delete('/aulas/' + r.id))) await this.changed('Aula eliminada');
  }
  async removeCycle(c: Cycle): Promise<void> {
    if (await this.ui.ask('Eliminar ciclo', `«${c.nombre}»`, { label: 'Eliminar', danger: true }) === null) return;
    if (await this.ui.run(() => this.api.delete('/ciclos/' + c.id))) await this.changed('Ciclo eliminado');
  }
}
