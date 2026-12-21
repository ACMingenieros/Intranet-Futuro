import { Component, computed, ElementRef, HostListener, inject, OnDestroy, signal, viewChild } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { HttpErrorResponse } from '@angular/common/http';
import { Router } from '@angular/router';
import { Api, errorText } from '../core/api';
import { ASSETS } from '../core/assets';
import { Auth } from '../core/auth';
import { fecha, fechaLarga, ZONE } from '../core/format';

interface PanelStudent { id: string; nombres: string; apellidos: string; aula: string; estado: 'ASISTIO' | 'TARDANZA' | null; hora: string | null; }
interface PanelState {
  ahora: string; fecha: string; aulas: { id: string; nombre: string; horaEntrada: string; toleranciaMin: number }[]; alumnos: PanelStudent[];
}
interface MarkResult {
  resultado: 'ASISTIO' | 'TARDANZA' | 'YA_MARCADO' | 'NO_ENCONTRADO' | 'NO_ACTIVO' | 'ERROR';
  nombre: string | null; estado: string | null; fecha: string; hora: string; aula: string | null; alumnoId?: string | null; mensaje?: string;
}
export const RESULT_MS = 4000;
const DOC_MIN = 6;
const DOC_MAX = 12;

@Component({
  selector: 'app-panel',
  imports: [FormsModule],
  template: `
    <main class="kiosk" aria-labelledby="kiosk-title">
      <header class="kiosk-header">
        <div class="kiosk-brand"><img [src]="assets.logo" alt="" /><div><h1 id="kiosk-title">Control de asistencia</h1><p>{{ roomsText() }}</p></div></div>
        <div class="kiosk-time"><strong>{{ clock() }}</strong><span class="capital">{{ day() }}</span></div>
        <button type="button" class="kiosk-exit" data-native-enter (click)="openExit()">Cerrar panel</button>
      </header>
      @if (problem()) { <p class="kiosk-problem" role="alert">{{ problem() }}</p> }
      <div class="kiosk-body">
        <section class="kiosk-pad" aria-label="Marcado de asistencia">
          <div class="roster-counts" aria-label="Resumen del aula">
            <span class="tag green">Asistidos {{ counts().on }}</span><span class="tag amber">Tardanzas {{ counts().late }}</span><span class="tag">Faltan marcar {{ counts().pending }}</span>
          </div>
          <div class="kiosk-card">
            <p class="kiosk-label">Ingresa tu documento (DNI, CE o pasaporte) y presiona Enter</p>
            <output class="kiosk-display" [class.empty]="!dni()">{{ dni() || '········' }}</output>
            <p class="kiosk-error" role="alert">{{ dniError() }}</p>
            <div class="keypad">
              @for (digit of keypad; track digit) { <button type="button" class="key" (click)="press(digit)">{{ digit }}</button> }
              <button type="button" class="key key-secondary" (click)="erase()">Borrar</button>
              <button type="button" class="key" (click)="press('0')">0</button>
              <button type="button" class="key key-secondary" (click)="clear()">Limpiar</button>
              <button type="button" class="key key-enter" [disabled]="busy()" (click)="submit()">{{ busy() ? 'Guardando…' : 'Enter' }}</button>
            </div>
          </div>
        </section>
      </div>
      @if (result(); as mark) {
        <div class="mark-overlay" (click)="dismiss()">
          <div class="mark-modal" [attr.data-kind]="kind(mark)" role="alertdialog" aria-labelledby="mark-title">
            <div class="mark-band">
              @if (photo(); as src) { <img class="mark-photo" [src]="src" alt="Foto del alumno" /> }
              @else { <span class="mark-symbol" aria-hidden="true">{{ symbol(mark) }}</span> }
              <h2 id="mark-title">{{ heading(mark) }}</h2>
            </div>
            <div class="mark-content">
              @if (mark.resultado === 'ASISTIO' || mark.resultado === 'TARDANZA') { <p class="mark-welcome">Hola, {{ mark.nombre }}. ¡Bienvenido(a)!</p> }
              <p>{{ detail(mark) }}</p>
              @if (mark.hora) {
                <div class="mark-when"><span>{{ mark.resultado === 'YA_MARCADO' ? 'Hora de tu marca' : 'Hora' }}</span><strong>{{ mark.hora }}</strong><small>{{ date(mark.fecha) }}</small></div>
              }
            </div>
          </div>
        </div>
      }
      @if (locked()) {
        <div class="mark-overlay">
          <form class="exit-card" data-native-enter (ngSubmit)="unlock()">
            <h2>Panel bloqueado</h2>
            <p>Se bloqueó por falta de uso. Escribe tu contraseña para volver a abrirlo.</p>
            <label class="field">Contraseña de {{ auth.me()?.nombre }}<input type="password" name="unlock" [(ngModel)]="unlockPassword" autocomplete="current-password" /></label>
            @if (lockError()) { <p class="form-error" role="alert">{{ lockError() }}</p> }
            <div class="form-actions"><button type="button" class="btn" (click)="exitLocked()">Cerrar panel</button><button type="submit" class="btn btn-primary">Reabrir panel</button></div>
          </form>
        </div>
      }
      @if (exiting()) {
        <div class="mark-overlay">
          <form class="exit-card" data-native-enter (ngSubmit)="exit()">
            <h2>Cerrar el panel</h2>
            <p>Solo {{ auth.me()?.nombre }} puede cerrarlo. Escribe tu contraseña.</p>
            <label class="field">Contraseña<input #exitInput type="password" name="clave" [(ngModel)]="password" autocomplete="current-password" /></label>
            @if (exitError()) { <p class="form-error" role="alert">{{ exitError() }}</p> }
            <div class="form-actions"><button type="button" class="btn" (click)="closeExit()">Volver al panel</button><button type="submit" class="btn btn-primary">Cerrar panel</button></div>
          </form>
        </div>
      }
    </main>
  `,
})
export class PanelPage implements OnDestroy {
  readonly auth = inject(Auth);
  private readonly api = inject(Api);
  private readonly router = inject(Router);
  readonly assets = ASSETS;
  readonly date = fecha;
  readonly keypad = ['1', '2', '3', '4', '5', '6', '7', '8', '9'];
  readonly exitInput = viewChild<ElementRef<HTMLInputElement>>('exitInput');
  readonly dni = signal('');
  readonly dniError = signal('');
  readonly busy = signal(false);
  readonly result = signal<MarkResult | null>(null);
  /** Foto del alumno que acaba de marcar, para que el auxiliar vea que es la persona correcta. */
  readonly photo = signal<string | null>(null);
  private photoRequest = 0;
  readonly state = signal<PanelState | null>(null);
  readonly problem = signal('');
  readonly exiting = signal(false);
  readonly exitError = signal('');
  password = '';
  unlockPassword = '';
  /** Tras 15 minutos sin uso el servidor solo acepta la contraseña, también si se recarga la página. */
  readonly locked = signal(this.auth.me()?.panelBloqueado ?? false);
  readonly lockError = signal('');
  /** Diferencia entre el reloj del servidor (el que vale) y el de este equipo. */
  private readonly offset = signal(0);
  private readonly now = signal(Date.now());
  private resultTimer?: ReturnType<typeof setTimeout>;
  private readonly clockTimer = setInterval(() => this.now.set(Date.now()), 1000);
  private readonly refreshTimer = setInterval(() => void this.load(), 30000);

  readonly clock = computed(() => new Intl.DateTimeFormat('es-PE',
    { timeZone: ZONE, hour: '2-digit', minute: '2-digit', second: '2-digit', hourCycle: 'h23' }).format(this.now() + this.offset()));
  readonly day = computed(() => this.state() ? fechaLarga(this.state()!.fecha) : '');
  readonly roomsText = computed(() => this.state()?.aulas
    .map(r => `${r.nombre} (puntual hasta ${addMinutes(r.horaEntrada, r.toleranciaMin)})`).join(' · ') ?? '');
  readonly counts = computed(() => {
    const all = this.state()?.alumnos ?? [];
    return {
      on: all.filter(s => s.estado === 'ASISTIO').length,
      late: all.filter(s => s.estado === 'TARDANZA').length,
      pending: all.filter(s => !s.estado).length,
    };
  });

  constructor() { if (!this.locked()) void this.load(); }
  ngOnDestroy(): void { clearInterval(this.clockTimer); clearInterval(this.refreshTimer); clearTimeout(this.resultTimer); this.setPhoto(null); }

  async load(): Promise<void> {
    if (this.locked()) return;
    try {
      const state = await this.api.get<PanelState>('/panel/estado');
      this.offset.set(Date.parse(state.ahora) - Date.now());
      this.state.set(state);
      this.problem.set('');
    } catch (e) {
      if (e instanceof HttpErrorResponse && e.status === 403) this.locked.set(true);
      else this.problem.set(errorText(e));
    }
  }

  press(digit: string): void {
    if (this.result()) this.dismiss();
    this.dniError.set('');
    this.dni.update(v => v.length < DOC_MAX ? v + digit : v);
  }
  erase(): void { this.dniError.set(''); this.dni.update(v => v.slice(0, -1)); }
  clear(): void { this.dniError.set(''); this.dni.set(''); }
  dismiss(): void { clearTimeout(this.resultTimer); this.result.set(null); this.setPhoto(null); }
  private setPhoto(url: string | null): void {
    const old = this.photo();
    if (old) URL.revokeObjectURL(old);
    this.photo.set(url);
  }

  @HostListener('window:keydown', ['$event'])
  onKey(event: KeyboardEvent): void {
    if (this.locked()) return;
    if (this.exiting()) { if (event.key === 'Escape') this.closeExit(); return; }
    if (event.ctrlKey || event.metaKey || event.altKey) return;
    if (/^[a-zA-Z0-9]$/.test(event.key)) { event.preventDefault(); if (!event.repeat) this.press(event.key.toUpperCase()); return; }
    if (event.key === 'Backspace') { event.preventDefault(); this.erase(); return; }
    if (event.key === 'Escape' || event.key === 'Delete') { event.preventDefault(); this.result() ? this.dismiss() : this.clear(); return; }
    if (event.key === 'Enter') {
      if ((event.target as HTMLElement | null)?.closest?.('[data-native-enter]')) return;
      event.preventDefault();
      if (!event.repeat) void this.submit();
    }
  }

  async submit(): Promise<void> {
    if (this.result()) return this.dismiss();
    const dni = this.dni();
    if (!dni || this.busy()) return;
    if (dni.length < DOC_MIN) return this.dniError.set(`El documento tiene al menos ${DOC_MIN} caracteres.`);
    this.busy.set(true);
    this.dni.set('');
    try {
      this.show(await this.api.post<MarkResult>('/panel/marcar', { dni }));
      void this.load();
    } catch (e) {
      // 401: la sesión terminó y la aplicación vuelve al ingreso.
      // 403: el panel se bloqueó por inactividad; se pide la contraseña para reabrirlo.
      if (e instanceof HttpErrorResponse && e.status === 403) this.locked.set(true);
      else if (!(e instanceof HttpErrorResponse && e.status === 401))
        this.show({ resultado: 'ERROR', nombre: null, estado: null, fecha: '', hora: '', aula: null, mensaje: errorText(e) });
    } finally {
      this.busy.set(false);
    }
  }
  private show(result: MarkResult): void {
    clearTimeout(this.resultTimer);
    this.setPhoto(null);
    this.result.set(result);
    const request = ++this.photoRequest;
    if (result.alumnoId && ['ASISTIO', 'TARDANZA', 'YA_MARCADO'].includes(result.resultado)) {
      void this.api.imageUrl(`/panel/foto/${result.alumnoId}`).then(url => {
        if (url && request === this.photoRequest && this.result() === result) this.setPhoto(url);
        else if (url) URL.revokeObjectURL(url);
      });
    }
    this.resultTimer = setTimeout(() => this.dismiss(), RESULT_MS);
  }

  kind(m: MarkResult): string {
    return { ASISTIO: 'ok', TARDANZA: 'late', YA_MARCADO: 'repeated', NO_ENCONTRADO: 'unknown', NO_ACTIVO: 'blocked', ERROR: 'unknown' }[m.resultado];
  }
  symbol(m: MarkResult): string { return m.resultado === 'ASISTIO' ? '✓' : m.resultado === 'TARDANZA' || m.resultado === 'YA_MARCADO' ? '!' : '✕'; }
  heading(m: MarkResult): string {
    return { ASISTIO: 'Asistido', TARDANZA: 'Tardanza', YA_MARCADO: 'Ya habías marcado', NO_ENCONTRADO: 'Documento no registrado',
      NO_ACTIVO: 'No se registró', ERROR: 'No se guardó' }[m.resultado];
  }
  detail(m: MarkResult): string {
    switch (m.resultado) {
      case 'ASISTIO': case 'TARDANZA': return m.aula ?? '';
      case 'YA_MARCADO': return `Quedaste como ${m.estado === 'TARDANZA' ? 'tardanza' : 'asistido'}. Se mantiene la primera marca.`;
      case 'NO_ENCONTRADO': return 'Revisa el número o avisa al auxiliar.';
      case 'NO_ACTIVO': return 'Tu matrícula no está activa. Avisa al auxiliar.';
      default: return `Tu asistencia NO quedó registrada. ${m.mensaje ?? ''}`;
    }
  }

  async unlock(): Promise<void> {
    if (!this.unlockPassword) return this.lockError.set('Escribe tu contraseña.');
    try {
      await this.api.post('/panel/abrir', { clave: this.unlockPassword });
      this.unlockPassword = '';
      this.lockError.set('');
      this.locked.set(false);
      await this.auth.loadMe();
      await this.load();
    } catch (e) {
      this.lockError.set(errorText(e));
      this.unlockPassword = '';
    }
  }

  /** Cierra desde el bloqueo con la misma contraseña (por ejemplo, si el turno ya terminó y hoy no hay más clases). */
  async exitLocked(): Promise<void> {
    if (!this.unlockPassword) return this.lockError.set('Escribe tu contraseña.');
    try {
      await this.api.post('/panel/salir', { clave: this.unlockPassword });
      await this.leave();
    } catch (e) {
      this.lockError.set(errorText(e));
      this.unlockPassword = '';
    }
  }
  private async leave(): Promise<void> {
    if (document.fullscreenElement) void document.exitFullscreen().catch(() => {});
    await this.auth.loadMe();
    await this.router.navigateByUrl('/marcar');
  }

  openExit(): void {
    this.dismiss(); this.clear(); this.password = ''; this.exitError.set('');
    this.exiting.set(true);
    setTimeout(() => this.exitInput()?.nativeElement.focus());
  }
  closeExit(): void { this.exiting.set(false); this.password = ''; }
  async exit(): Promise<void> {
    if (!this.password) return this.exitError.set('Escribe tu contraseña.');
    try {
      await this.api.post('/panel/salir', { clave: this.password });
      await this.leave();
    } catch (e) {
      this.exitError.set(errorText(e));
      this.password = '';
    }
  }
}

export function addMinutes(time: string, minutes: number): string {
  const [h, m] = time.split(':').map(Number);
  const total = Math.min(h * 60 + m + minutes, 23 * 60 + 59);
  return `${String(Math.floor(total / 60)).padStart(2, '0')}:${String(total % 60).padStart(2, '0')}`;
}
