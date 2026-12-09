import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { errorText } from '../core/api';
import { ASSETS } from '../core/assets';
import { Auth } from '../core/auth';

@Component({
  selector: 'app-login',
  imports: [FormsModule],
  template: `
    <main class="login-layout">
      <section class="login-panel">
        <div class="login-panel-inner">
          <img class="login-logo" [src]="assets.logo" alt="Academia Futuro" />
          <h1>Intranet académica</h1>
          <p class="intro">Ingresa con el usuario que te entregó la administración.</p>
          <form class="form login-form" (ngSubmit)="submit()">
            <label class="field">Usuario<input name="login" [(ngModel)]="login" autocomplete="username" autocapitalize="none" spellcheck="false" required autofocus /></label>
            <label class="field">Contraseña<input name="clave" [type]="show() ? 'text' : 'password'" [(ngModel)]="clave" autocomplete="current-password" required /></label>
            <label class="check"><input type="checkbox" (change)="show.set($any($event.target).checked)" /> Mostrar contraseña</label>
            @if (error()) { <p class="form-error" role="alert">{{ error() }}</p> }
            <button type="submit" class="btn btn-primary btn-block" [disabled]="busy()">{{ busy() ? 'Ingresando…' : 'Ingresar' }}</button>
          </form>
          <p class="login-help">Estudiantes: tu usuario es tu número de documento. ¿Olvidaste tu contraseña? Pídele una nueva a la academia.</p>
        </div>
      </section>
      <section class="login-visual" aria-hidden="true">
        <img [src]="assets.photo" alt="" />
        <div class="login-visual-copy"><span class="visual-rule"></span><p>Academia Preuniversitaria Futuro</p></div>
      </section>
    </main>
  `,
})
export class LoginPage {
  private readonly auth = inject(Auth);
  readonly assets = ASSETS;
  readonly busy = signal(false);
  readonly error = signal('');
  readonly show = signal(false);
  login = '';
  clave = '';

  async submit(): Promise<void> {
    if (!this.login.trim() || !this.clave) return this.error.set('Escribe tu usuario y contraseña.');
    this.busy.set(true);
    this.error.set('');
    try {
      await this.auth.login(this.login, this.clave);
    } catch (e) {
      this.error.set(errorText(e));
      this.clave = '';
    } finally {
      this.busy.set(false);
    }
  }
}
