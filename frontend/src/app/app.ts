import { Component, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ASSETS } from './core/assets';
import { Auth } from './core/auth';
import { Ui } from './core/ui';
import { LoginPage } from './pages/login';
import { PanelPage } from './pages/panel';
import { PortalPage } from './pages/portal';
import { AccessList } from './shared/access-list';
import { Modal } from './shared/modal';
import { PasswordForm } from './shared/password-form';
import { Shell } from './shell';

@Component({
  selector: 'app-root',
  imports: [FormsModule, LoginPage, PanelPage, PortalPage, Shell, Modal, PasswordForm, AccessList],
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
    @if (ui.accesses().length) { <app-access-list /> }
    @if (ui.confirmation(); as ask) {
      <app-modal [title]="ask.title" (closed)="ui.answer(null)">
        <form class="form" (ngSubmit)="accept()">
          <p>{{ ask.message }}</p>
          @if (ask.reason) { <label class="field">{{ ask.reason }}<input name="reason" [(ngModel)]="reason" maxlength="300" autocomplete="off" /></label> }
          <div class="form-actions"><button type="button" class="btn" (click)="cancel()">Cancelar</button><button type="submit" class="btn" [class.btn-danger]="ask.danger" [class.btn-primary]="!ask.danger" [disabled]="ask.reason && !reason.trim()">{{ ask.label ?? 'Confirmar' }}</button></div>
        </form>
      </app-modal>
    }
    @if (ui.toast(); as toast) {
      <div class="toast" [class.toast-error]="toast.error" [attr.role]="toast.error ? 'alert' : 'status'"><span>{{ toast.text }}</span>@if (toast.error) { <button type="button" class="btn" (click)="ui.dismiss()">Cerrar</button> }</div>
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
