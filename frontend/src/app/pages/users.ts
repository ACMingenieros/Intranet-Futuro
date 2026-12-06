import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Api, errorText } from '../core/api';
import { Auth } from '../core/auth';
import { fechaHora, ROLE_LABEL } from '../core/format';
import { Role, Room, UserRow } from '../core/models';
import { Ui } from '../core/ui';
import { Modal } from '../shared/modal';

const CAN: Record<Role, string> = {
  SUPERADMIN: 'Todo, excepto marcar asistencia en el panel. Es el único que crea usuarios y aulas.',
  DIRECTOR: 'Crea y cierra mataderos, ve la clave, aprueba justificaciones, consulta pagos, reportes y el registro de actividad.',
  SECRETARIA: 'Registra alumnos y apoderados, cobra y gestiona cuotas, registra justificaciones, ve reportes.',
  AUXILIAR: 'Solo sus aulas: abre el panel de marcado, corrige asistencia con motivo y sube notas de mataderos. Ve cobros, pagos y deudores de todas las aulas; registrar pagos requiere el permiso adicional.',
};

/** Contraseña temporal sin caracteres que se confundan (0/O, 1/l/I). */
function temporary(): string {
  const letters = 'abcdefghijkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789';
  const random = crypto.getRandomValues(new Uint32Array(10));
  return Array.from(random, n => letters[n % letters.length]).join('');
}

@Component({
  selector: 'app-users',
  imports: [FormsModule, Modal],
  template: `
    <div class="page-title"><div><h1>Usuarios</h1><p>Cada persona con su propia cuenta: así el registro de actividad dice quién hizo cada cambio.</p></div>
      <div class="title-actions"><button type="button" class="btn btn-primary" (click)="open(null)">Nuevo usuario</button></div>
    </div>
    <section class="surface"><div class="table-wrap"><table>
      <thead><tr><th>Nombre</th><th>Usuario</th><th>Rol</th><th>Aulas</th><th>Último ingreso</th><th>Estado</th><th></th></tr></thead>
      <tbody>
        @for (u of users(); track u.id) {
          <tr [class.muted]="!u.activo"><td>{{ u.nombre }}</td><td>{{ u.login }}</td><td>{{ roles[u.rol] }}</td><td>{{ u.rol === 'AUXILIAR' ? roomNames(u) : 'Todas' }}</td><td>{{ dateTime(u.ultimoIngreso) }}</td>
            <td><span class="tag" [class.green]="u.activo">{{ u.activo ? 'Activo' : 'Inactivo' }}</span>@if (u.debeCambiarClave) { <small class="block">clave temporal</small> }</td>
            <td class="row-actions"><button type="button" class="btn" (click)="open(u)">Editar</button>@if (u.id !== auth.me()?.id) { <button type="button" class="btn" (click)="openReset(u)">Restablecer clave</button> }</td></tr>
        }
      </tbody>
    </table></div></section>
    <section class="surface"><div class="section-heading"><div><h2>Qué puede hacer cada rol</h2></div></div>
      <dl class="role-list">@for (r of roleKeys; track r) { <div><dt>{{ roles[r] }}</dt><dd>{{ can[r] }}</dd></div> }</dl>
    </section>
    @if (editing()) {
      <app-modal [title]="current ? 'Editar usuario' : 'Nuevo usuario'" (closed)="editing.set(false)">
        <form class="form" (ngSubmit)="save()">
          <label class="field">Nombre completo<input name="nombre" [(ngModel)]="form.nombre" maxlength="120" required autocomplete="off" /></label>
          <label class="field">Usuario para ingresar<input name="login" [(ngModel)]="form.login" maxlength="60" required [disabled]="!!current" autocomplete="off" autocapitalize="none" placeholder="Ej. mrojas" /></label>
          <label class="field">Rol<select name="rol" [(ngModel)]="form.rol">@for (r of roleKeys; track r) { <option [value]="r">{{ roles[r] }}</option> }</select></label>
          <p class="hint">{{ can[form.rol] }}</p>
          @if (form.rol === 'AUXILIAR') {
            <fieldset><legend>Aulas asignadas</legend>
              @for (r of rooms(); track r.id) { <label class="check"><input type="checkbox" [checked]="form.aulaIds.includes(r.id)" (change)="toggle(r.id)" /> {{ r.nombre }}</label> }
              @empty { <p class="empty">Primero crea las aulas.</p> }
            </fieldset>
          }
          @if (form.rol === 'AUXILIAR') {
            <fieldset><legend>Permisos adicionales</legend>
              <label class="check"><input type="checkbox" [checked]="form.extras.includes('PAGOS_GESTIONAR')" (change)="toggleExtra('PAGOS_GESTIONAR')" /> Registrar cobros y pagos de todas las aulas</label>
            </fieldset>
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
  readonly roles = ROLE_LABEL;
  readonly can = CAN;
  readonly roleKeys: Role[] = ['AUXILIAR', 'SECRETARIA', 'DIRECTOR', 'SUPERADMIN'];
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
  private blank() { return { nombre: '', login: '', rol: 'AUXILIAR' as Role, aulaIds: [] as string[], extras: [] as string[], activo: true, clave: '' }; }
  toggleExtra(permiso: string): void {
    this.form.extras = this.form.extras.includes(permiso) ? this.form.extras.filter(x => x !== permiso) : [...this.form.extras, permiso];
  }
  async load(): Promise<void> {
    await this.ui.run(async () => {
      const [users, rooms] = await Promise.all([this.api.get<UserRow[]>('/usuarios'), this.api.get<Room[]>('/aulas')]);
      this.users.set(users);
      this.rooms.set(rooms);
    });
  }
  roomNames(u: UserRow): string { return this.rooms().filter(r => u.aulaIds.includes(r.id)).map(r => r.nombre).join(', ') || 'Ninguna'; }
  toggle(id: string): void {
    this.form.aulaIds = this.form.aulaIds.includes(id) ? this.form.aulaIds.filter(x => x !== id) : [...this.form.aulaIds, id];
  }
  open(u: UserRow | null): void {
    this.current = u;
    this.form = u ? { nombre: u.nombre, login: u.login, rol: u.rol, aulaIds: [...u.aulaIds], extras: [...(u.permisosExtra ?? [])], activo: u.activo, clave: '' } : this.blank();
    this.error.set('');
    this.editing.set(true);
  }
  openReset(u: UserRow): void { this.newPassword = temporary(); this.error.set(''); this.resetting.set(u); }
  async save(): Promise<void> {
    const f = this.form;
    try {
      let id = this.current?.id;
      if (this.current) await this.api.put('/usuarios/' + id, { nombre: f.nombre, rol: f.rol, aulaIds: f.aulaIds, activo: f.activo });
      else id = (await this.api.post<{ id: string }>('/usuarios', { login: f.login, nombre: f.nombre, rol: f.rol, aulaIds: f.aulaIds, clave: f.clave })).id;
      await this.api.put(`/usuarios/${id}/permisos`, { permisos: f.extras });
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
