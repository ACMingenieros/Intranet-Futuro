import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Api } from '../core/api';
import { Auth } from '../core/auth';
import { Ui } from '../core/ui';

@Component({
  selector: 'app-settings',
  imports: [FormsModule],
  template: `
    <div class="page-title"><div><h1>Configuración</h1></div></div>
    <section class="surface padded narrow-card">
      <h2>Academia</h2>
      <form class="form" (ngSubmit)="saveName()"><label class="field">Nombre<input name="nombre" [(ngModel)]="name" maxlength="120" required /></label><div class="form-actions"><button type="submit" class="btn btn-primary">Guardar</button></div></form>
    </section>
    @if (auth.can('EXPORTAR_TODO')) {
      <section class="surface padded narrow-card">
        <h2>Exportar todos los datos</h2>
        <p>Un solo Excel con alumnos, apoderados, aulas, usuarios (sin contraseñas), asistencia, mataderos, respuestas, notas, cuotas, pagos y registro de actividad.</p>
        <p class="hint">Contiene datos personales: guárdalo en un lugar seguro. No reemplaza a la copia de respaldo de la base de datos (ver README, sección Respaldos).</p>
        <button type="button" class="btn btn-primary" [disabled]="busy()" (click)="exportAll()">Descargar Excel</button>
      </section>
    }
    @if (demo(); as d) {
      <section class="surface padded narrow-card">
        <h2>Datos de ejemplo</h2>
        @if (d.hayDemo) { <p>Hay datos ficticios cargados. Al quitarlos se borran también sus marcas, notas y pagos.</p><button type="button" class="btn btn-danger" [disabled]="busy()" (click)="removeDemo()">Quitar datos de ejemplo</button> }
        @else if (d.puedeCargar) { <p>Carga aulas, alumnos, asistencia, mataderos y pagos inventados para probar el sistema.</p><button type="button" class="btn" [disabled]="busy()" (click)="loadDemo()">Cargar datos de ejemplo</button> }
        @else { <p>Los datos de ejemplo solo se cargan cuando el sistema no tiene aulas ni alumnos.</p> }
      </section>
    }
  `,
})
export class SettingsPage {
  readonly auth = inject(Auth);
  private readonly api = inject(Api);
  private readonly ui = inject(Ui);
  readonly demo = signal<{ hayDemo: boolean; puedeCargar: boolean } | null>(null);
  readonly busy = signal(false);
  name = this.auth.me()?.academia ?? '';

  constructor() { void this.loadState(); }
  private async loadState(): Promise<void> { await this.ui.run(async () => this.demo.set(await this.api.get('/demo'))); }
  async saveName(): Promise<void> {
    if (await this.ui.run(() => this.api.put('/ajustes', { nombre: this.name }), 'Nombre guardado')) await this.ui.run(() => this.auth.loadMe());
  }
  async exportAll(): Promise<void> {
    this.busy.set(true);
    await this.ui.run(() => this.api.download('/exportar/todo'), 'Datos exportados');
    this.busy.set(false);
  }
  private async demoAction(action: () => Promise<unknown>, message: string): Promise<void> {
    this.busy.set(true);
    if (await this.ui.run(action, message)) this.ui.paymentsChanged.update(n => n + 1);
    await Promise.all([this.loadState(), this.ui.run(() => this.auth.loadMe())]);
    this.busy.set(false);
  }
  loadDemo(): void { void this.demoAction(() => this.api.post('/demo'), 'Datos de ejemplo cargados'); }
  async removeDemo(): Promise<void> {
    if (await this.ui.ask('Quitar datos de ejemplo', 'Se borran los datos ficticios y todo lo registrado sobre ellos.', { label: 'Quitar', danger: true }) === null) return;
    await this.demoAction(() => this.api.delete('/demo'), 'Datos de ejemplo eliminados');
  }
}
