import { Component, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ASSETS } from './core/assets';
import { Auth } from './core/auth';
import { Ui } from './core/ui';
import { LoginPage } from './pages/login';
import { PanelPage } from './pages/panel';
import { PortalPage } from './pages/portal';
import { Modal } from './shared/modal';
import { PasswordForm } from './shared/password-form';
import { Shell } from './shell';

@Component({
  selector: 'app-root',
  imports: [FormsModule, LoginPage, PanelPage, PortalPage, Shell, Modal, PasswordForm],
  template: `
    @if (!auth.ready()) {
      <main class="loading" role="status">
        <img [src]="assets.logo" alt="" />
        @if (auth.offline()) { <p>No se pudo conectar con el servidor.</p><button type="button" class="btn btn-primary" (click)="auth.init()">Reintentar</button> }
        @else { <p>Conectando…</p> }
      </main>
    } @else {
      @if (auth.me(); as me) {
        @if (me.debeCambiarClave) {
          <main class="center-card">
            <section class="surface padded">
              <h2>Cambia tu contraseña</h2>
              <p>{{ me.nombre }}, esta es una contraseña temporal. Define una propia para continuar.</p>
              <app-password-form (done)="passwordChanged()" />
              <button type="button" class="btn btn-link" (click)="auth.logout()">Salir</button>
            </section>
          </main>
        } @else if (me.tipo === 'ALUMNO') {
          <app-portal />
        } @else if (me.enPanel) {
          <app-panel />
        } @else {
          <app-shell />
        }
      } @else {
        <app-login />
      }
    }
    @if (ui.confirmation(); as ask) {
      <app-modal [title]="ask.title" [alert]="true" (closed)="cancel()">
        <div class="sweet-alert" [class.sweet-alert-danger]="ask.danger">
          <div class="sweet-alert-icon" aria-hidden="true">
            @if (ask.danger) {
              <svg viewBox="0 0 48 48" fill="none"><path d="M24 5.5 44 40H4L24 5.5Z"/><path d="M24 17v11m0 6h.02"/></svg>
            } @else {
              <svg viewBox="0 0 48 48" fill="none"><circle cx="24" cy="24" r="19"/><path d="M19.5 18a4.7 4.7 0 1 1 7.8 3.5c-2.5 2.1-3.3 3-3.3 5.5m0 5h.02"/></svg>
            }
          </div>
          <h2>{{ ask.title }}</h2>
          <form class="sweet-alert-form" (ngSubmit)="accept()">
            <p class="sweet-alert-message">{{ ask.message }}</p>
            @if (ask.reason) { <label class="field">{{ ask.reason }}<input name="reason" [(ngModel)]="reason" maxlength="300" autocomplete="off" /></label> }
            <div class="sweet-alert-actions"><button type="button" class="btn" (click)="cancel()">Cancelar</button><button type="submit" class="btn" [class.btn-danger]="ask.danger" [class.btn-primary]="!ask.danger" [disabled]="ask.reason && !reason.trim()">{{ ask.label ?? 'Confirmar' }}</button></div>
          </form>
        </div>
      </app-modal>
    }
    @if (ui.toast(); as toast) {
      <div class="toast" [class.toast-error]="toast.error" [attr.role]="toast.error ? 'alert' : 'status'" [attr.aria-live]="toast.error ? 'assertive' : 'polite'">
        <span class="toast-icon" aria-hidden="true">
          @if (toast.error) { <svg viewBox="0 0 24 24" fill="none"><path d="M12 3 22 21H2L12 3Z"/><path d="M12 9v5m0 3h.01"/></svg> }
          @else { <svg viewBox="0 0 24 24" fill="none"><circle cx="12" cy="12" r="9"/><path d="m8 12 2.5 2.5L16.5 9"/></svg> }
        </span>
        <span class="toast-copy"><strong>{{ toast.error ? 'No se pudo completar' : 'Listo' }}</strong><span>{{ toast.text }}</span></span>
        <button type="button" class="toast-close" aria-label="Cerrar aviso" (click)="ui.dismiss()"><svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><path d="m6 6 12 12M18 6 6 18"/></svg></button>
      </div>
    }
  `,
})
export class App {
  readonly auth = inject(Auth);
  readonly ui = inject(Ui);
  readonly assets = ASSETS;
  reason = '';

  cancel(): void { this.reason = ''; this.ui.answer(null); }
  accept(): void {
    const value = this.reason.trim();
    this.reason = '';
    this.ui.answer(value);
  }
  passwordChanged(): void {
    this.ui.notify('Contraseña actualizada');
    void this.ui.run(() => this.auth.loadMe());
  }
}
