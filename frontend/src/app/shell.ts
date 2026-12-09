import { Component, computed, DestroyRef, effect, inject, signal, untracked } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { NavigationEnd, Router, RouterLink, RouterOutlet } from '@angular/router';
import { filter, map } from 'rxjs';
import { Api } from './core/api';
import { ASSETS } from './core/assets';
import { Auth } from './core/auth';
import { fecha, money } from './core/format';
import { Debtor, Notices, Permission } from './core/models';

/** Aviso de /api/notificaciones: clases de hoy, listas sin tomar, mensualidad sin configurar, deudores. */
interface Aviso { tipo: string; texto: string; }
import { Ui } from './core/ui';
import { Modal } from './shared/modal';
import { PasswordForm } from './shared/password-form';

interface Item { path: string; label: string; icon: string; permission?: Permission; group?: string; }
const MENU: Item[] = [
  { path: '/', label: 'Inicio', icon: 'home' },
  { path: '/marcar', label: 'Marcar asistencia', icon: 'id', permission: 'PANEL', group: 'Asistencia' },
  { path: '/asistencia', label: 'Registro', icon: 'check', permission: 'ASISTENCIA_VER', group: 'Asistencia' },
  { path: '/justificaciones', label: 'Justificaciones', icon: 'file', permission: 'ASISTENCIA_VER', group: 'Asistencia' },
  { path: '/horarios', label: 'Horarios', icon: 'calendar', permission: 'AULAS_VER', group: 'Académico' },
  { path: '/mataderos', label: 'Mataderos', icon: 'target', permission: 'MATADERO_VER', group: 'Académico' },
  { path: '/resultados', label: 'Resultados', icon: 'chart', permission: 'MATADERO_VER', group: 'Académico' },
  { path: '/alumnos', label: 'Estudiantes', icon: 'users', permission: 'ALUMNOS_VER', group: 'Académico' },
  { path: '/apoderados', label: 'Apoderados', icon: 'heart', permission: 'APODERADOS', group: 'Académico' },
  { path: '/aulas', label: 'Aulas y ciclos', icon: 'building', permission: 'AULAS_GESTIONAR', group: 'Académico' },
  { path: '/pagos', label: 'Pagos', icon: 'clipboard', permission: 'PAGOS_VER', group: 'Administración' },
  { path: '/reportes', label: 'Reportes', icon: 'trophy', permission: 'REPORTES', group: 'Administración' },
  { path: '/usuarios', label: 'Usuarios', icon: 'shield', permission: 'USUARIOS', group: 'Administración' },
  { path: '/roles', label: 'Roles y permisos', icon: 'id', permission: 'USUARIOS', group: 'Administración' },
  { path: '/bitacora', label: 'Registro de actividad', icon: 'calendar', permission: 'BITACORA', group: 'Administración' },
  { path: '/configuracion', label: 'Configuración', icon: 'settings', permission: 'AJUSTES', group: 'Administración' },
];

@Component({
  selector: 'app-shell',
  imports: [RouterLink, RouterOutlet, Modal, PasswordForm],
  template: `
    <svg class="icon-sprite" xmlns="http://www.w3.org/2000/svg" aria-hidden="true">
      <symbol id="icon-home" viewBox="0 0 24 24"><path d="m3 10 9-7 9 7v10a1 1 0 0 1-1 1h-5v-7H9v7H4a1 1 0 0 1-1-1z"/></symbol>
      <symbol id="icon-building" viewBox="0 0 24 24"><path d="M4 21V5a2 2 0 0 1 2-2h12a2 2 0 0 1 2 2v16M2 21h20M8 7h2m4 0h2M8 11h2m4 0h2M8 15h2m4 0h2M10 21v-4h4v4"/></symbol>
      <symbol id="icon-users" viewBox="0 0 24 24"><circle cx="9" cy="8" r="3"/><path d="M3 21v-2a6 6 0 0 1 12 0v2M17 5a3 3 0 0 1 0 6m4 10v-2a6 6 0 0 0-4-5.66"/></symbol>
      <symbol id="icon-heart" viewBox="0 0 24 24"><path d="M20.8 8.2c0 4-8.8 10-8.8 10s-8.8-6-8.8-10a5 5 0 0 1 8.8-3.1 5 5 0 0 1 8.8 3.1Z"/></symbol>
      <symbol id="icon-clipboard" viewBox="0 0 24 24"><rect x="5" y="4" width="14" height="18" rx="2"/><path d="M9 4V2h6v2M9 10h6m-6 4h6m-6 4h4"/></symbol>
      <symbol id="icon-shield" viewBox="0 0 24 24"><path d="m12 2 9 4v6c0 6-4 9-9 10-5-1-9-4-9-10V6z"/><path d="m9 12 2 2 4-4"/></symbol>
      <symbol id="icon-check" viewBox="0 0 24 24"><rect x="3" y="3" width="18" height="18" rx="3"/><path d="m7 12 3 3 7-7"/></symbol>
      <symbol id="icon-target" viewBox="0 0 24 24"><circle cx="12" cy="12" r="9"/><circle cx="12" cy="12" r="5"/><circle cx="12" cy="12" r="1"/></symbol>
      <symbol id="icon-chart" viewBox="0 0 24 24"><path d="M3 21h18M6 17v-5m6 5V5m6 12V9"/></symbol>
      <symbol id="icon-settings" viewBox="0 0 24 24"><circle cx="12" cy="12" r="3"/><path d="m10 2-.5 2.2-2 .9-2-.9-2 3.4 1.6 1.6-.2 2.2L3 13l1.3 3.8 2.2-.1 1.7 1.3.5 2.2h4l.5-2.2 1.7-1.3 2.2.1L19 13l-1.9-1.6-.2-2.2 1.6-1.6-2-3.4-2 .9-2-.9L12 2z"/></symbol>
      <symbol id="icon-calendar" viewBox="0 0 24 24"><rect x="3" y="5" width="18" height="16" rx="2"/><path d="M7 2v6m10-6v6M3 10h18"/></symbol>
      <symbol id="icon-id" viewBox="0 0 24 24"><rect x="2" y="4" width="20" height="16" rx="2"/><circle cx="8" cy="11" r="2"/><path d="M5 16a3 3 0 0 1 6 0m3-6h5m-5 4h5"/></symbol>
      <symbol id="icon-file" viewBox="0 0 24 24"><path d="M5 2h9l5 5v15H5zM14 2v5h5M8 12h8m-8 4h8"/></symbol>
      <symbol id="icon-trophy" viewBox="0 0 24 24"><path d="M7 3h10v7a5 5 0 0 1-10 0zm0 2H3v4a4 4 0 0 0 4 4m10-8h4v4a4 4 0 0 1-4 4m-5 2v4m-5 2h10"/></symbol>
      <symbol id="icon-bell" viewBox="0 0 24 24"><path d="M18 8a6 6 0 0 0-12 0c0 7-3 8-3 10h18c0-2-3-3-3-10ZM10 21h4"/></symbol>
    </svg>
    <div class="workspace" [class.menu-open]="mobileMenu()" [class.sidebar-collapsed]="collapsed()">
      @if (mobileMenu()) { <button type="button" class="menu-scrim" aria-label="Cerrar navegación" (click)="mobileMenu.set(false)"></button> }
      <aside class="sidebar" aria-label="Navegación principal">
        <div class="sidebar-brand"><img [src]="assets.logo" alt="" /><div><strong>SIGA Futuro</strong><span>{{ auth.me()?.academia }}</span></div><button type="button" class="collapse-button" [attr.aria-label]="collapsed() ? 'Expandir menú' : 'Colapsar menú'" (click)="collapsed.set(!collapsed())">{{ collapsed() ? '›' : '‹' }}</button></div>
        <nav>
          @for (item of menu(); track item.path; let i = $index) {
            @if (item.group && item.group !== menu()[i - 1]?.group) { <p class="nav-group">{{ item.group }}</p> }
            <div class="nav-module"><a class="module-button" [routerLink]="item.path" [class.active]="isActive(item.path)" [attr.aria-current]="isActive(item.path) ? 'page' : null" [attr.title]="collapsed() ? item.label : null" [attr.aria-label]="item.label"><svg class="nav-icon" aria-hidden="true"><use [attr.href]="spriteUrl(item.icon)" /></svg><span class="module-label">{{ item.label }}</span></a></div>
          }
        </nav>
      </aside>
      <div class="workspace-main">
        <header class="workspace-header">
          <button type="button" class="mobile-menu-button" aria-label="Abrir menú" (click)="mobileMenu.set(!mobileMenu())">☰</button>
          <div class="header-context"><span class="header-overline">SIGA Futuro</span><strong>{{ title() }}</strong></div>
          <div class="header-actions">
            @if (auth.can('EXPORTAR_TODO')) { <button type="button" class="btn export-all" [disabled]="exporting()" (click)="exportAll()" title="Descargar todos los datos en Excel">{{ exporting() ? 'Exportando…' : 'Exportar todo' }}</button> }
            <div class="popover-anchor">
                <button type="button" class="icon-button" [attr.aria-expanded]="open() === 'bell'" [attr.aria-label]="'Avisos: ' + debtorCount() + ' pendientes'" (click)="toggle('bell')">
                  <svg class="nav-icon" aria-hidden="true"><use [attr.href]="spriteUrl('bell')" /></svg>
                  @if (debtorCount()) { <span class="badge">{{ debtorCount() > 99 ? '99+' : debtorCount() }}</span> }
                </button>
                @if (open() === 'bell') {
                  <div class="popover bell-panel">
                    <h3>Avisos</h3>
                    <ul>
                      @for (x of visibles(); track $index) { <li><span>{{ x.texto }}</span></li> }
                      @empty { <li class="empty">Sin avisos pendientes.</li> }
                    </ul>
                    @if (notices(); as n) {
                      <h3>Deben mensualidad ({{ n.vencidos.length }})</h3>
                      <ul>
                        @for (d of n.vencidos.slice(0, 30); track d.alumnoId) { <li><button type="button" (click)="goDebtor(d)"><span><b>{{ d.apellidos }}, {{ d.nombres }}</b><small>{{ d.aula }} · {{ d.cuotas }} cuota(s) · desde {{ date(d.vence) }}</small></span><strong class="down">{{ cash(d.saldo) }}</strong></button></li> }
                        @empty { <li class="empty">Nadie tiene deuda vencida.</li> }
                      </ul>
                      <h3>Vencen en los próximos {{ n.diasAviso }} días ({{ n.porVencer.length }})</h3>
                      <ul>
                        @for (d of n.porVencer.slice(0, 15); track d.alumnoId) { <li><button type="button" (click)="goDebtor(d)"><span><b>{{ d.apellidos }}, {{ d.nombres }}</b><small>{{ d.aula }} · vence {{ date(d.vence) }}</small></span><strong>{{ cash(d.saldo) }}</strong></button></li> }
                        @empty { <li class="empty">Sin vencimientos próximos.</li> }
                      </ul>
                      <a class="btn btn-block" routerLink="/pagos" (click)="open.set('')">Ver todos en Pagos</a>
                    } @else if (auth.can('PAGOS_VER')) { <p class="empty">Cargando…</p> }
                  </div>
                }
              </div>
            <div class="popover-anchor">
              <button type="button" class="user-button" [attr.aria-expanded]="open() === 'user'" (click)="toggle('user')"><span class="avatar" aria-hidden="true">{{ auth.me()?.nombre?.charAt(0) }}</span><span class="user-name"><b>{{ auth.me()?.nombre }}</b><small>{{ auth.me()?.rol }}</small></span></button>
              @if (open() === 'user') {
                <div class="popover user-panel">
                  <button type="button" class="menu-item" (click)="open.set(''); passwordOpen.set(true)">Cambiar mi contraseña</button>
                  <button type="button" class="menu-item" (click)="auth.logout()">Cerrar sesión</button>
                </div>
              }
            </div>
          </div>
        </header>
        @if (open()) { <button type="button" class="popover-scrim" aria-label="Cerrar" (click)="open.set('')"></button> }
        <main class="page"><router-outlet /></main>
      </div>
    </div>
    @if (passwordOpen()) {
      <app-modal title="Cambiar mi contraseña" (closed)="passwordOpen.set(false)">
        <app-password-form (done)="passwordOpen.set(false); ui.notify('Contraseña actualizada')" />
      </app-modal>
    }
  `,
})
export class Shell {
  readonly auth = inject(Auth);
  readonly ui = inject(Ui);
  private readonly api = inject(Api);
  private readonly router = inject(Router);
  readonly assets = ASSETS;
  readonly date = fecha;
  readonly cash = money;
  readonly mobileMenu = signal(false);
  readonly collapsed = signal(false);
  readonly open = signal<'' | 'bell' | 'user'>('');
  readonly passwordOpen = signal(false);
  readonly exporting = signal(false);
  readonly notices = signal<Notices | null>(null);
  readonly avisos = signal<Aviso[]>([]);
  /** Los deudores ya se muestran en su propia sección; aquí van los demás avisos. */
  readonly visibles = computed(() => this.avisos().filter(a => a.tipo !== 'DEUDORES'));
  readonly debtorCount = computed(() => (this.notices()?.vencidos.length ?? 0) + this.visibles().length);
  readonly menu = computed(() => {
    const permissions = this.auth.me()?.permisos ?? [];
    return MENU.filter(item => !item.permission || permissions.includes(item.permission));
  });
  private readonly url = toSignal(this.router.events.pipe(filter(e => e instanceof NavigationEnd), map(() => this.router.url)),
    { initialValue: this.router.url });
  readonly title = computed(() => {
    const path = this.url().split('?')[0];
    const item = [...MENU].reverse().find(i => i.path !== '/' && (path === i.path || path.startsWith(i.path + '/')));
    return path.startsWith('/mataderos/') ? 'Matadero' : item?.label ?? 'Inicio';
  });

  constructor() {
    const timer = setInterval(() => void this.loadAvisos(), 60_000);
    inject(DestroyRef).onDestroy(() => clearInterval(timer));
    void this.loadAvisos();
    effect(() => {
      this.url();
      untracked(() => { this.mobileMenu.set(false); this.open.set(''); });
    });
    effect(() => {
      this.ui.paymentsChanged();
      untracked(() => void this.loadNotices());
    });
  }

  isActive(path: string): boolean {
    const url = this.url().split('?')[0];
    return path === '/' ? url === '/' : url === path || url.startsWith(path + '/');
  }
  /** Con rutas por hash, la referencia al ícono debe incluir la dirección actual. */
  spriteUrl(icon: string): string { return '#icon-' + icon; }

  async loadAvisos(): Promise<void> {
    if (!this.auth.me()) return;
    try { this.avisos.set(await this.api.get<Aviso[]>('/notificaciones')); } catch { /* la campana no bloquea el trabajo */ }
  }
  async loadNotices(): Promise<void> {
    if (!this.auth.can('PAGOS_VER')) return;
    try { this.notices.set(await this.api.get<Notices>('/pagos/avisos')); } catch { /* la campana no bloquea el trabajo */ }
  }
  toggle(which: 'bell' | 'user'): void {
    const next = this.open() === which ? '' : which;
    this.open.set(next);
    if (next === 'bell') { void this.loadAvisos(); void this.loadNotices(); }
  }
  goDebtor(debtor: Debtor): void {
    this.open.set('');
    void this.router.navigate(['/pagos'], { queryParams: { alumno: debtor.alumnoId, vista: 'cuotas' } });
  }
  async exportAll(): Promise<void> {
    this.exporting.set(true);
    await this.ui.run(() => this.api.download('/exportar/todo'), 'Datos exportados');
    this.exporting.set(false);
  }
}
