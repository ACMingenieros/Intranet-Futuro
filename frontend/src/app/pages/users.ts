import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Api, errorText } from '../core/api';
import { Auth } from '../core/auth';
import { fechaHora } from '../core/format';
import { Permission, PermissionInfo, RoleRow, Room, UserRow } from '../core/models';
import { Ui } from '../core/ui';
import { Modal } from '../shared/modal';
import { PermissionPicker } from '../shared/permission-picker';

/** Contraseña temporal sin caracteres que se confundan (0/O, 1/l/I). */
function temporary(): string {
  const letters = 'abcdefghijkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789';
  const random = crypto.getRandomValues(new Uint32Array(10));
  return Array.from(random, n => letters[n % letters.length]).join('');
}

@Component({
  selector: 'app-users',
  imports: [FormsModule, RouterLink, Modal, PermissionPicker],
  template: `
    <div class="page-title"><div><h1>Usuarios</h1><p>Cada persona con su propia cuenta: así el registro de actividad dice quién hizo cada cambio.</p></div>
      <div class="title-actions"><button type="button" class="btn btn-primary" (click)="open(null)">Nuevo usuario</button></div>
    </div>
    <section class="surface"><div class="table-wrap"><table>
      <thead><tr><th>Nombre</th><th>Usuario</th><th>Rol</th><th>Aulas</th><th>Último ingreso</th><th>Estado</th><th></th></tr></thead>
      <tbody>
        @for (u of users(); track u.id) {
          <tr [class.muted]="!u.activo"><td>{{ u.nombre }}</td><td>{{ u.login }}</td><td>{{ u.rol }}@if (u.permisosExtra.length) { <small class="block">+{{ u.permisosExtra.length }} permiso(s) adicional(es)</small> }</td><td>{{ allRooms(u.rolId, u.permisosExtra) ? 'Todas' : roomNames(u) }}</td><td>{{ dateTime(u.ultimoIngreso) }}</td>
            <td><span class="tag" [class.green]="u.activo">{{ u.activo ? 'Activo' : 'Inactivo' }}</span>@if (u.debeCambiarClave) { <small class="block">clave temporal</small> }</td>
            <td class="row-actions"><button type="button" class="btn" (click)="open(u)">Editar</button>@if (u.id !== auth.me()?.id && (!u.superadmin || auth.me()?.superadmin)) { <button type="button" class="btn" (click)="openReset(u)">Restablecer clave</button> }</td></tr>
        }
      </tbody>
    </table></div></section>
    @if (editing()) {
      <app-modal [title]="current ? 'Editar usuario' : 'Nuevo usuario'" (closed)="editing.set(false)">
        <form class="form" (ngSubmit)="save()">
          <label class="field">Nombre completo<input name="nombre" [(ngModel)]="form.nombre" maxlength="120" required autocomplete="off" /></label>
          <label class="field">Usuario para ingresar<input name="login" [(ngModel)]="form.login" maxlength="60" required [disabled]="!!current" autocomplete="off" autocapitalize="none" placeholder="Ej. mrojas" /></label>
          <label class="field">Rol<select name="rol" [(ngModel)]="form.rolId" required><option value="" disabled>Elige un rol</option>@for (r of roles(); track r.id) { <option [value]="r.id">{{ r.nombre }}</option> }</select></label>
          @if (role(form.rolId); as r) { <p class="hint">{{ r.descripcion ?? '' }} <a routerLink="/roles">Ver sus permisos</a></p> }
          @if (form.rolId && !allRooms(form.rolId, form.extras)) {
            <fieldset><legend>Aulas asignadas (este rol solo ve sus aulas)</legend>
              @for (r of rooms(); track r.id) { <label class="check"><input type="checkbox" [checked]="form.aulaIds.includes(r.id)" (change)="toggle(r.id)" /> {{ r.nombre }}</label> }
              @empty { <p class="empty">Primero crea las aulas.</p> }
            </fieldset>
          }
          @if (form.rolId && !role(form.rolId)?.superadmin) {
            <details class="permission-extra"><summary>Permisos adicionales solo para esta persona ({{ form.extras.length }})</summary>
              <app-permission-picker [catalog]="catalog()" [locked]="role(form.rolId)?.permisos ?? []" [(value)]="form.extras" />
            </details>
          }
          @if (current) { <label class="check"><input type="checkbox" name="activo" [(ngModel)]="form.activo" /> Cuenta activa</label> }
          @else { <label class="field">Contraseña temporal (la cambiará al ingresar)<input name="clave" [(ngModel)]="form.clave" required autocomplete="off" /></label><button type="button" class="btn" (click)="form.clave = generate()">Generar una</button> }
          @if (error()) { <p class="form-error" role="alert">{{ error() }}</p> }
          <div class="form-actions"><button type="button" class="btn" (click)="editing.set(false)">Cancelar</button><button type="submit" class="btn btn-primary">Guardar</button></div>
        </form>
      </app-modal>
    }
    @if (resetting(); as u) {
      <app-modal title="Restablecer contraseña" (closed)="resetting.set(null)">
        <form class="form" (ngSubmit)="reset(u)">
          <p>{{ u.nombre }} ({{ u.login }}). Se cerrarán sus sesiones y deberá definir una contraseña propia.</p>
          <label class="field">Contraseña temporal<input name="clave" [(ngModel)]="newPassword" required autocomplete="off" /></label>
          <p class="hint">Anótala antes de guardar: no se vuelve a mostrar.</p>
          @if (error()) { <p class="form-error" role="alert">{{ error() }}</p> }
          <div class="form-actions"><button type="button" class="btn" (click)="resetting.set(null)">Cancelar</button><button type="submit" class="btn btn-primary">Restablecer</button></div>
        </form>
      </app-modal>
    }
  `,
})
export class UsersPage {
  readonly auth = inject(Auth);
  private readonly api = inject(Api);
  private readonly ui = inject(Ui);
  readonly roles = signal<RoleRow[]>([]);
  readonly catalog = signal<PermissionInfo[]>([]);
  readonly dateTime = fechaHora;
  readonly generate = temporary;
  readonly users = signal<UserRow[]>([]);
  readonly rooms = signal<Room[]>([]);
  readonly editing = signal(false);
  readonly resetting = signal<UserRow | null>(null);
  readonly error = signal('');
  current: UserRow | null = null;
  newPassword = '';
  form = this.blank();

  constructor() { void this.load(); }
  private blank() { return { nombre: '', login: '', rolId: '', aulaIds: [] as string[], extras: [] as Permission[], activo: true, clave: '' }; }
  role(id: string): RoleRow | undefined { return this.roles().find(r => r.id === id); }
  /** Con TODAS_LAS_AULAS (por su rol o como permiso adicional) no se asignan aulas. */
  allRooms(rolId: string, extras: string[]): boolean {
    const r = this.role(rolId);
    return !!r && (r.superadmin || r.permisos.includes('TODAS_LAS_AULAS') || extras.includes('TODAS_LAS_AULAS'));
  }
  async load(): Promise<void> {
    await this.ui.run(async () => {
      const [users, rooms, roles, catalog] = await Promise.all([this.api.get<UserRow[]>('/usuarios'), this.api.get<Room[]>('/aulas'),
        this.api.get<RoleRow[]>('/roles'), this.api.get<PermissionInfo[]>('/roles/permisos')]);
      this.users.set(users);
      this.rooms.set(rooms);
      this.roles.set(roles);
      this.catalog.set(catalog);
    });
  }
  roomNames(u: UserRow): string { return this.rooms().filter(r => u.aulaIds.includes(r.id)).map(r => r.nombre).join(', ') || 'Ninguna'; }
  toggle(id: string): void {
    this.form.aulaIds = this.form.aulaIds.includes(id) ? this.form.aulaIds.filter(x => x !== id) : [...this.form.aulaIds, id];
  }
  open(u: UserRow | null): void {
    this.current = u;
    this.form = u ? { nombre: u.nombre, login: u.login, rolId: u.rolId, aulaIds: [...u.aulaIds], extras: [...(u.permisosExtra ?? [])] as Permission[], activo: u.activo, clave: '' } : this.blank();
    this.error.set('');
    this.editing.set(true);
  }
  openReset(u: UserRow): void { this.newPassword = temporary(); this.error.set(''); this.resetting.set(u); }
  async save(): Promise<void> {
    const f = this.form;
    if (!f.rolId) return this.error.set('Elige un rol.');
    // Lo que ya da el rol no se guarda como adicional.
    const extras = f.extras.filter(p => !this.role(f.rolId)?.permisos.includes(p));
    try {
      let id = this.current?.id;
      if (this.current) await this.api.put('/usuarios/' + id, { nombre: f.nombre, rolId: f.rolId, aulaIds: f.aulaIds, activo: f.activo });
      else id = (await this.api.post<{ id: string }>('/usuarios', { login: f.login, nombre: f.nombre, rolId: f.rolId, aulaIds: f.aulaIds, clave: f.clave })).id;
      await this.api.put(`/usuarios/${id}/permisos`, { permisos: extras });
      this.editing.set(false);
      this.ui.notify('Usuario guardado');
      await Promise.all([this.load(), this.ui.run(() => this.auth.loadMe())]);
    } catch (e) { this.error.set(errorText(e)); }
  }
  async reset(u: UserRow): Promise<void> {
    try {
      await this.api.post(`/usuarios/${u.id}/clave`, { clave: this.newPassword });
      this.resetting.set(null);
      this.newPassword = '';
      this.ui.notify('Contraseña restablecida');
      await this.load();
    } catch (e) { this.error.set(errorText(e)); }
  }
}
