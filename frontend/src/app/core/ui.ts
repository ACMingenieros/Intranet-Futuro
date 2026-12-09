import { Injectable, signal } from '@angular/core';
import { errorText } from './api';
import { StudentAccess } from './models';

export interface Ask { label?: string; danger?: boolean; reason?: string; }
export interface Confirmation extends Ask { title: string; message: string; resolve: (value: string | null) => void; }

/** Avisos y confirmaciones. */
@Injectable({ providedIn: 'root' })
export class Ui {
  readonly confirmation = signal<Confirmation | null>(null);
  readonly toast = signal<{ text: string; error: boolean } | null>(null);
  /** Cambia cuando se registran pagos o alumnos, para refrescar la campana. */
  readonly paymentsChanged = signal(0);
  /** Accesos al portal recién generados: se muestran una sola vez para anotarlos o descargarlos. */
  readonly accesses = signal<StudentAccess[]>([]);
  private timer?: ReturnType<typeof setTimeout>;

  /** Devuelve el motivo escrito ('' si no se pide) o null si se cancela. */
  ask(title: string, message: string, options: Ask = {}): Promise<string | null> {
    this.confirmation()?.resolve(null);
    return new Promise(resolve => this.confirmation.set({ title, message, ...options, resolve }));
  }
  answer(value: string | null): void {
    const current = this.confirmation();
    this.confirmation.set(null);
    current?.resolve(value);
  }
  notify(text: string): void { this.show(text, false, 3500); }
  error(error: unknown): void { this.show(errorText(error), true, 9000); }
  dismiss(): void { clearTimeout(this.timer); this.toast.set(null); }
  private show(text: string, error: boolean, ms: number): void {
    clearTimeout(this.timer);
    this.toast.set({ text, error });
    this.timer = setTimeout(() => this.toast.set(null), ms);
  }
  /** Ejecuta una acción, avisa el resultado y devuelve si salió bien. */
  async run(action: () => Promise<unknown>, success?: string): Promise<boolean> {
    try {
      await action();
      if (success) this.notify(success);
      return true;
    } catch (error) {
      this.error(error);
      return false;
    }
  }
}

