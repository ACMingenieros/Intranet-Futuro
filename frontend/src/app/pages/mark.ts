import { Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { Api } from '../core/api';
import { Auth } from '../core/auth';
import { Ui } from '../core/ui';

/** El auxiliar elige sus aulas y abre la pantalla de marcado. */
@Component({
  selector: 'app-mark',
  imports: [FormsModule, RouterLink],
  template: `
    <div class="page-title"><div><h1>Marcar asistencia</h1><p>Abre el panel al inicio del turno y deja la pantalla a la vista de los alumnos. Mientras esté abierto, nadie puede entrar al resto de la intranet sin tu contraseña.</p></div></div>
    <section class="surface padded narrow-card">
      @if (rooms().length) {
        <fieldset><legend>Aulas que van a marcar en esta pantalla</legend>
          @for (room of rooms(); track room.id) { <label class="check"><input type="checkbox" [checked]="chosen().includes(room.id)" (change)="toggle(room.id)" /> {{ room.nombre }}</label> }
        </fieldset>
        <label class="field">Tu contraseña para abrir el panel<input type="password" name="clave" [(ngModel)]="password" autocomplete="current-password" /></label>
        <button type="button" class="btn btn-primary btn-block" [disabled]="!chosen().length || !password || busy()" (click)="open()">Abrir panel de marcado</button>
        <p class="hint">Para cerrarlo se pide tu contraseña. Si olvidaste marcar a alguien, corrígelo luego en <a routerLink="/asistencia">Registro</a>; la corrección queda anotada.</p>
      } @else {
        <p class="empty">No tienes aulas asignadas. Pide al superadministrador que te asigne al menos una.</p>
      }
    </section>
  `,
})
export class MarkPage {
  private readonly api = inject(Api);
  private readonly auth = inject(Auth);
  private readonly ui = inject(Ui);
  readonly rooms = computed(() => this.auth.me()?.aulas ?? []);
  readonly chosen = signal<string[]>(this.rooms().length === 1 ? [this.rooms()[0].id] : []);
  readonly busy = signal(false);
  password = '';

  toggle(id: string): void {
    this.chosen.update(list => list.includes(id) ? list.filter(x => x !== id) : [...list, id]);
  }
  async open(): Promise<void> {
    this.busy.set(true);
    // El navegador solo permite pantalla completa como respuesta directa a un clic.
    void document.documentElement.requestFullscreen?.().catch(() => {});
    await this.ui.run(async () => {
      await this.api.post('/panel/abrir', { aulaIds: this.chosen(), clave: this.password });
      this.password = '';
      await this.auth.loadMe();
    });
    this.busy.set(false);
  }
}
