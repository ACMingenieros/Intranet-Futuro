import { Component, inject, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Api, errorText } from '../core/api';

@Component({
  selector: 'app-password-form',
  imports: [FormsModule],
  template: `
    <form class="form" (ngSubmit)="save()">
      <label class="field">Contraseña actual<input type="password" name="actual" [(ngModel)]="actual" autocomplete="current-password" required /></label>
      <label class="field">Contraseña nueva (mínimo 8 caracteres)<input type="password" name="nueva" [(ngModel)]="nueva" autocomplete="new-password" required /></label>
      <label class="field">Repite la contraseña nueva<input type="password" name="repetida" [(ngModel)]="repetida" autocomplete="new-password" required /></label>
      @if (error()) { <p class="form-error" role="alert">{{ error() }}</p> }
      <div class="form-actions"><button type="submit" class="btn btn-primary" [disabled]="busy()">Cambiar contraseña</button></div>
    </form>
  `,
})
export class PasswordForm {
  private readonly api = inject(Api);
  readonly done = output<void>();
  readonly error = signal('');
  readonly busy = signal(false);
  actual = ''; nueva = ''; repetida = '';

  async save(): Promise<void> {
    if (this.nueva !== this.repetida) return this.error.set('Las dos contraseñas nuevas no coinciden.');
    this.busy.set(true);
    this.error.set('');
    try {
      await this.api.post('/auth/clave', { actual: this.actual, nueva: this.nueva });
      this.done.emit();
    } catch (e) {
      this.error.set(errorText(e));
    } finally {
      this.busy.set(false);
    }
  }
}
