import { Component, effect, inject, input, signal, untracked } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { Api, errorText } from '../core/api';
import { Auth } from '../core/auth';
import { fecha, fechaHora, money, num } from '../core/format';
import { Student, StudentAccess } from '../core/models';
import { Ui } from '../core/ui';
import { Status } from '../shared/status';
import { StudentForm } from '../shared/student-form';

interface Record_ {
  alumno: Student;
  marcas: { fecha: string; hora: string; estado: string; origen: string }[];
  justificaciones: { fecha: string; motivo: string; estado: string }[];
  mataderos?: { id: string; fecha: string; titulo: string; estado: string; respuestas: string; nota: number | null; maximo: number }[];
  apoderados?: { id: string; nombres: string; apellidos: string; telefono: string | null; parentesco: string }[];
  cargos?: { id: string; concepto: string; vence: string; monto: number; pagado: number; anulado: boolean }[];
  acceso?: { usuario: string; activo: boolean; claveEsDocumento: boolean; ultimoIngreso: string | null } | null;
}
type Tab = 'asistencia' | 'mataderos' | 'apoderados' | 'pagos';

@Component({
  selector: 'app-student',
  imports: [RouterLink, Status, StudentForm],
  template: `
    <a class="btn exam-back" routerLink="/alumnos"><svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="m15 18-6-6 6-6M9 12h12"/></svg>Volver a estudiantes</a>
    @if (data(); as d) {
      <div class="page-title"><div><h1>{{ d.alumno.apellidos }}, {{ d.alumno.nombres }}</h1><p>{{ d.alumno.tipoDocumento === 'PASAPORTE' ? 'Pasaporte' : d.alumno.tipoDocumento }} {{ d.alumno.dni }} · {{ d.alumno.aula }}</p></div>
        <div class="title-actions">
          @if (auth.can('ALUMNOS_ELIMINAR')) { <button type="button" class="btn" (click)="remove(d.alumno)">Eliminar</button> }
          @if (auth.can('ALUMNOS_GESTIONAR')) { <button type="button" class="btn btn-primary" (click)="editing.set(true)">Editar</button> }
        </div>
      </div>
      <dl class="facts surface padded">
        <div><dt>Estado</dt><dd><app-status [value]="d.alumno.estado" /></dd></div>
        <div><dt>Condición</dt><dd>{{ d.alumno.condicion }}</dd></div>
        <div><dt>Carrera</dt><dd>{{ d.alumno.carrera ?? '—' }}</dd></div>
        <div><dt>Teléfono</dt><dd>{{ d.alumno.telefono ?? '—' }}</dd></div>
        <div><dt>Fecha de alta</dt><dd>{{ date(d.alumno.fechaAlta) }}</dd></div>
        @if (d.acceso !== undefined) {
          <div class="student-portal-fact"><dt>Portal del estudiante</dt><dd>
            @if (d.acceso) {
              <div class="student-portal-inline"><span class="tag" [class.green]="d.acceso.activo" [class.red]="!d.acceso.activo">{{ d.acceso.activo ? 'Activo' : 'Desactivado' }}</span><div class="student-portal-details"><strong class="mono">{{ d.acceso.usuario }}</strong><small>{{ d.acceso.ultimoIngreso ? 'Último ingreso ' + dateTime(d.acceso.ultimoIngreso) : 'Aún no inicia sesión' }}</small></div>@if (auth.can('ALUMNOS_ACCESO')) { <button type="button" class="btn btn-link student-portal-action" (click)="access(d)">Restablecer clave</button> }</div>
            } @else {
              <div class="student-portal-inline"><span class="tag amber">Sin acceso</span>@if (auth.can('ALUMNOS_ACCESO')) { <button type="button" class="btn btn-link student-portal-action" (click)="access(d)"><svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M12 5v14M5 12h14"/></svg>Crear acceso</button> }</div>
            }
          </dd></div>
        }
        @if (d.alumno.mensualidad !== undefined) { <div><dt>Mensualidad</dt><dd>{{ d.alumno.mensualidad === null ? 'General' : cash(d.alumno.mensualidad) }} · día {{ d.alumno.diaPago ?? 'general' }}</dd></div> }
      </dl>
      <div class="tabs" role="tablist">
        <button type="button" role="tab" [attr.aria-selected]="tab() === 'asistencia'" (click)="tab.set('asistencia')">Asistencia</button>
        @if (d.mataderos) { <button type="button" role="tab" [attr.aria-selected]="tab() === 'mataderos'" (click)="tab.set('mataderos')">Mataderos</button> }
        @if (d.apoderados) { <button type="button" role="tab" [attr.aria-selected]="tab() === 'apoderados'" (click)="tab.set('apoderados')">Apoderados</button> }
        @if (d.cargos) { <button type="button" role="tab" [attr.aria-selected]="tab() === 'pagos'" (click)="tab.set('pagos')">Pagos</button> }
      </div>
      <section class="surface"><div class="table-wrap">
        @switch (tab()) {
          @case ('asistencia') {
            <table><thead><tr><th>Fecha</th><th>Hora</th><th>Estado</th><th>Registro</th></tr></thead><tbody>
              @for (m of d.marcas; track m.fecha) { <tr><td>{{ date(m.fecha) }}</td><td>{{ m.hora }}</td><td><app-status [value]="m.estado" /></td><td>{{ m.origen === 'MANUAL' ? 'Corrección manual' : 'Panel' }}</td></tr> }
              @empty { <tr><td colspan="4" class="empty">Sin marcas</td></tr> }
            </tbody></table>
            @if (d.justificaciones.length) {
              <table><thead><tr><th>Justificación del</th><th>Motivo</th><th>Estado</th></tr></thead><tbody>
                @for (j of d.justificaciones; track $index) { <tr><td>{{ date(j.fecha) }}</td><td>{{ j.motivo }}</td><td><app-status [value]="j.estado" /></td></tr> }
              </tbody></table>
            }
          }
          @case ('mataderos') {
            <table><thead><tr><th>Fecha</th><th>Matadero</th><th>Marcadas</th><th>Nota</th></tr></thead><tbody>
              @for (m of d.mataderos; track m.id) { <tr class="clickable-row" role="link" tabindex="0" (click)="openMatadero($event, m.id)" (keydown.enter)="openMatadero($event, m.id)"><td>{{ date(m.fecha) }}</td><td><a [routerLink]="['/mataderos', m.id]" (click)="$event.stopPropagation()">{{ m.titulo }}</a></td><td class="mono">{{ m.respuestas }}</td><td>{{ m.nota === null ? 'Al cerrar' : n(m.nota) + ' / ' + n(m.maximo) }}</td></tr> }
              @empty { <tr><td colspan="4" class="empty">Sin mataderos rendidos</td></tr> }
            </tbody></table>
          }
          @case ('apoderados') {
            <table><thead><tr><th>Nombre</th><th>Parentesco</th><th>Teléfono</th></tr></thead><tbody>
              @for (a of d.apoderados; track a.id) { <tr><td>{{ a.apellidos }}, {{ a.nombres }}</td><td>{{ a.parentesco }}</td><td>{{ a.telefono ?? '—' }}</td></tr> }
              @empty { <tr><td colspan="3" class="empty">Sin apoderados. <a routerLink="/apoderados">Registrar</a></td></tr> }
            </tbody></table>
          }
          @case ('pagos') {
            <table><thead><tr><th>Concepto</th><th>Vence</th><th>Monto</th><th>Pagado</th><th>Saldo</th></tr></thead><tbody>
              @for (c of d.cargos; track c.id) { <tr [class.muted]="c.anulado"><td>{{ c.concepto }}@if (c.anulado) { (anulado) }</td><td>{{ date(c.vence) }}</td><td>{{ cash(c.monto) }}</td><td>{{ cash(c.pagado) }}</td><td>{{ cash(c.anulado ? 0 : c.monto - c.pagado) }}</td></tr> }
              @empty { <tr><td colspan="5" class="empty">Sin cuotas</td></tr> }
            </tbody></table>
            <p class="padded"><a class="btn" routerLink="/pagos" [queryParams]="{ alumno: d.alumno.id, vista: 'cuotas' }">Gestionar en Pagos</a></p>
          }
        }
      </div></section>
      @if (editing()) { <app-student-form [student]="d.alumno" (closed)="editing.set(false)" (saved)="editing.set(false); load()" /> }
    } @else if (error()) { <p class="form-error">{{ error() }}</p> } @else { <p class="empty">Cargando…</p> }
  `,
})
export class StudentPage {
  readonly auth = inject(Auth);
  private readonly api = inject(Api);
  private readonly ui = inject(Ui);
  private readonly router = inject(Router);
  readonly id = input.required<string>();
  readonly data = signal<Record_ | null>(null);
  readonly error = signal('');
  readonly tab = signal<Tab>('asistencia');
  readonly editing = signal(false);
  readonly date = fecha;
  readonly dateTime = fechaHora;
  readonly cash = money;
  readonly n = num;

  constructor() { effect(() => { this.id(); untracked(() => void this.load()); }); }
  openMatadero(event: Event, id: string): void {
    if ((event.target as HTMLElement).closest('a,button,input,select')) return;
    void this.router.navigate(['/mataderos', id]);
  }
  async load(): Promise<void> {
    try { this.data.set(await this.api.get<Record_>('/alumnos/' + this.id())); this.error.set(''); }
    catch (e) { this.error.set(errorText(e)); }
  }
  async access(d: Record_): Promise<void> {
    if (d.acceso && await this.ui.ask('Restablecer contraseña del portal', `La contraseña de ${d.alumno.nombres} volverá a ser su número de documento y se cerrarán sus sesiones abiertas.`, { label: 'Restablecer' }) === null) return;
    await this.ui.run(async () => {
      await this.api.post<StudentAccess>(`/alumnos/${d.alumno.id}/acceso`);
      await this.load();
    }, 'Listo: entra con su documento como usuario y contraseña');
  }
  async remove(student: Student): Promise<void> {
    if (await this.ui.ask('Eliminar estudiante', `Se eliminará a ${student.apellidos}, ${student.nombres}. Solo es posible si no tiene asistencias, notas ni pagos.`, { label: 'Eliminar', danger: true }) === null) return;
    if (await this.ui.run(() => this.api.delete('/alumnos/' + student.id), 'Estudiante eliminado')) {
      this.ui.paymentsChanged.update(n => n + 1);
      void this.router.navigateByUrl('/alumnos');
    }
  }
}
