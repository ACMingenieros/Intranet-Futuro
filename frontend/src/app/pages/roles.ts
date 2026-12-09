import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Api, errorText } from '../core/api';
import { Auth } from '../core/auth';
import { Permission, PermissionInfo, RoleRow } from '../core/models';
import { Ui } from '../core/ui';
import { Modal } from '../shared/modal';
import { PermissionPicker } from '../shared/permission-picker';

@Component({
  selector: 'app-roles',
  imports: [FormsModule, Modal, PermissionPicker],
  template: `
    <div class="page-title"><div><h1>Roles y permisos</h1><p>Un rol es un conjunto de permisos. Crea los que necesite la academia y asígnalos en Usuarios.</p></div>
      @if (owner()) { <div class="title-actions"><button type="button" class="btn btn-primary" (click)="open(null)">Nuevo rol</button></div> }
    </div>
    @if (!owner()) { <p class="hint">Solo el superadministrador crea y cambia roles.</p> }
    <section class="surface"><div class="table-wrap"><table>
      <thead><tr><th>Rol</th><th>Permisos</th><th>Usuarios</th><th></th></tr></thead>
      <tbody>
        @for (r of roles(); track r.id) {
          <tr><td><b>{{ r.nombre }}</b>@if (r.descripcion) { <small class="block">{{ r.descripcion }}</small> }</td>
            <td class="wrap">{{ r.superadmin ? 'Todos (no se modifica)' : labels(r.permisos) }}</td><td>{{ r.usuarios }}</td>
            <td class="row-actions">@if (owner() && !r.superadmin) { <button type="button" class="btn" (click)="open(r)">Editar</button><button type="button" class="btn" (click)="remove(r)">Eliminar</button> }</td></tr>
        } @empty { <tr><td colspan="4" class="empty">Cargando…</td></tr> }
      </tbody>
    </table></div></section>
    @if (editing()) {
      <app-modal [title]="current ? 'Editar rol' : 'Nuevo rol'" [wide]="true" (closed)="editing.set(false)">
        <form class="form" (ngSubmit)="save()">
          <label class="field">Nombre del rol<input name="nombre" [(ngModel)]="nombre" maxlength="60" required autocomplete="off" placeholder="Ej. Tutor, Caja, Coordinador" /></label>
          <label class="field">Descripción (opcional)<input name="descripcion" [(ngModel)]="descripcion" maxlength="300" autocomplete="off" /></label>
          <app-permission-picker [catalog]="catalog()" [(value)]="permisos" />
          @if (error()) { <p class="form-error" role="alert">{{ error() }}</p> }
          <div class="form-actions"><button type="button" class="btn" (click)="editing.set(false)">Cancelar</button><button type="submit" class="btn btn-primary">Guardar</button></div>
        </form>
      </app-modal>
    }
  `,
})
export class RolesPage {
  private readonly auth = inject(Auth);
  private readonly api = inject(Api);
  private readonly ui = inject(Ui);
  readonly owner = computed(() => this.auth.me()?.superadmin ?? false);
  readonly roles = signal<RoleRow[]>([]);
  readonly catalog = signal<PermissionInfo[]>([]);
  readonly editing = signal(false);
  readonly error = signal('');
  current: RoleRow | null = null;
  nombre = '';
  descripcion = '';
  permisos: Permission[] = [];

  constructor() { void this.load(); }
  async load(): Promise<void> {
    await this.ui.run(async () => {
      const [roles, catalog] = await Promise.all([this.api.get<RoleRow[]>('/roles'), this.api.get<PermissionInfo[]>('/roles/permisos')]);
      this.roles.set(roles);
      this.catalog.set(catalog);
    });
  }
  labels(codes: Permission[]): string {
    if (!codes.length) return 'Ninguno';
    return this.catalog().filter(p => codes.includes(p.codigo)).map(p => p.descripcion.split(/[.(]/)[0].trim()).join(' · ');
  }
  open(r: RoleRow | null): void {
    this.current = r;
    this.nombre = r?.nombre ?? '';
    this.descripcion = r?.descripcion ?? '';
    this.permisos = [...(r?.permisos ?? [])];
    this.error.set('');
    this.editing.set(true);
  }
  async save(): Promise<void> {
    const body = { nombre: this.nombre, descripcion: this.descripcion, permisos: this.permisos };
    try {
      if (this.current) await this.api.put('/roles/' + this.current.id, body);
      else await this.api.post('/roles', body);
      this.editing.set(false);
      this.ui.notify('Rol guardado');
      await this.load();
    } catch (e) { this.error.set(errorText(e)); }
  }
  async remove(r: RoleRow): Promise<void> {
    if (await this.ui.ask('Eliminar rol', `Se eliminará el rol «${r.nombre}». Solo es posible si nadie lo tiene asignado.`, { label: 'Eliminar', danger: true }) === null) return;
    if (await this.ui.run(() => this.api.delete('/roles/' + r.id), 'Rol eliminado')) await this.load();
  }
}
