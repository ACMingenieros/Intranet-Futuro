import { Component, inject, input, OnInit, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Api, errorText } from '../core/api';
import { Auth } from '../core/auth';
import { CAREERS, CONDITIONS, DOCUMENT_TYPES, today } from '../core/format';
import { DocumentType, Room, Student, StudentAccess } from '../core/models';
import { Ui } from '../core/ui';
import { Modal } from './modal';

@Component({
  selector: 'app-student-form',
  imports: [FormsModule, Modal],
  template: `
    <app-modal [title]="student() ? 'Editar estudiante' : 'Nuevo estudiante'" [wide]="true" (closed)="closed.emit()">
      <form class="form" (ngSubmit)="save()">
        <div class="form-row">
          <label class="field">Documento<select name="tipoDocumento" [(ngModel)]="form.tipoDocumento">@for (t of docTypes; track t[0]) { <option [value]="t[0]">{{ t[1].label }}</option> }</select></label>
          <label class="field">Número ({{ doc().hint }})<input name="dni" [(ngModel)]="form.dni" [attr.inputmode]="doc().numeric ? 'numeric' : null" [maxlength]="doc().max" [pattern]="doc().pattern" required /></label>
          <label class="field">Nombres<input name="nombres" [(ngModel)]="form.nombres" maxlength="100" required /></label>
          <label class="field">Apellidos<input name="apellidos" [(ngModel)]="form.apellidos" maxlength="100" required /></label>
        </div>
        <div class="form-row">
          <label class="field">Aula<select name="aulaId" [(ngModel)]="form.aulaId" required><option value="">Elige…</option>@for (r of rooms(); track r.id) { @if (r.activa || r.id === form.aulaId) { <option [value]="r.id">{{ r.nombre }}</option> } }</select></label>
          <label class="field">Condición<select name="condicion" [(ngModel)]="form.condicion">@for (c of conditions; track c) { <option [value]="c">{{ c }}</option> }</select></label>
          @if (auth.can('ALUMNOS_GESTIONAR')) { <div class="row-actions"><input name="nuevaCondicion" [(ngModel)]="newCondition" maxlength="40" placeholder="Nueva condición" /><button type="button" class="btn" (click)="addCondition()">Crear condición</button></div> }
          <label class="field">Carrera<input name="carrera" [(ngModel)]="form.carrera" list="careers" maxlength="80" /><datalist id="careers">@for (c of careers; track c) { <option [value]="c"></option> }</datalist></label>
        </div>
        <div class="form-row">
          <label class="field">Teléfono<input name="telefono" [(ngModel)]="form.telefono" maxlength="20" inputmode="tel" /></label>
          <label class="field">Estado<select name="estado" [(ngModel)]="form.estado"><option value="ACTIVA">Activa</option><option value="PENDIENTE">Pendiente</option><option value="RETIRADA">Retirada</option></select></label>
          <label class="field">Fecha de alta<input type="date" name="fechaAlta" [(ngModel)]="form.fechaAlta" required /></label>
        </div>
        <fieldset><legend>Mensualidad (deja en blanco para usar la general)</legend>
          <div class="form-row">
            <label class="field">Monto mensual (S/)<input type="number" name="mensualidad" [(ngModel)]="form.mensualidad" min="0" step="0.01" placeholder="General" /></label>
            <label class="field">Día de pago<input type="number" name="diaPago" [(ngModel)]="form.diaPago" min="1" max="31" step="1" placeholder="General" /></label>
            <label class="field">Cobrar desde<input type="date" name="cobroDesde" [(ngModel)]="form.cobroDesde" /></label>
          </div>
          <p class="hint">Monto 0 = no paga (beca). Los cambios no alteran las cuotas ya generadas; esas se editan en Pagos.</p>
        </fieldset>
        <fieldset><legend>Foto del estudiante</legend>
          <div class="form-row photo-row">
            @if (preview(); as src) { <img class="student-photo" [src]="src" alt="Foto del estudiante" /> } @else { <p class="hint">Sin foto.</p> }
            <label class="field">JPG o PNG, máximo 2 MB<input type="file" accept="image/jpeg,image/png" (change)="pick($event)" /></label>
          </div>
          <p class="hint">Sirve para verificar la identidad al marcar. Se reduce a 480 px y se guarda en el servidor.</p>
        </fieldset>
        @if (error()) { <p class="form-error" role="alert">{{ error() }}</p> }
        <div class="form-actions"><button type="button" class="btn" (click)="closed.emit()">Cancelar</button><button type="submit" class="btn btn-primary" [disabled]="busy()">Guardar</button></div>
      </form>
    </app-modal>
  `,
})
export class StudentForm implements OnInit {
  private readonly api = inject(Api);
  private readonly ui = inject(Ui);
  readonly auth = inject(Auth);
  readonly student = input<Student | null>(null);
  readonly closed = output<void>();
  readonly saved = output<string>();
  readonly rooms = signal<Room[]>([]);
  readonly preview = signal<string | null>(null);
  private foto: File | null = null;
  readonly error = signal('');
  readonly busy = signal(false);
  conditions: string[] = CONDITIONS;
  newCondition = '';
  readonly conditionsReady = this.api.get<string[]>('/condiciones').then(list => (this.conditions = list)).catch(() => undefined);
  readonly careers = CAREERS;
  readonly docTypes = Object.entries(DOCUMENT_TYPES);
  readonly doc = () => DOCUMENT_TYPES[this.form.tipoDocumento];
  form = {
    tipoDocumento: 'DNI' as DocumentType, dni: '', nombres: '', apellidos: '', carrera: '', condicion: 'CPU', aulaId: '', telefono: '', estado: 'ACTIVA',
    fechaAlta: today(), mensualidad: null as number | null, diaPago: null as number | null, cobroDesde: '',
  };

  async addCondition(): Promise<void> {
    const nombre = this.newCondition.trim();
    if (!nombre) return;
    if (await this.ui.run(() => this.api.post('/condiciones', { nombre }), 'Condición creada')) {
      this.form.condicion = nombre;
      this.newCondition = '';
      this.conditions = await this.api.get<string[]>('/condiciones');
    }
  }

  async ngOnInit(): Promise<void> {
    const s = this.student();
    if (s) this.form = {
      tipoDocumento: s.tipoDocumento ?? 'DNI', dni: s.dni, nombres: s.nombres, apellidos: s.apellidos, carrera: s.carrera ?? '', condicion: s.condicion,
      aulaId: s.aulaId, telefono: s.telefono ?? '', estado: s.estado, fechaAlta: s.fechaAlta,
      mensualidad: s.mensualidad ?? null, diaPago: s.diaPago ?? null, cobroDesde: s.cobroDesde ?? '',
    };
    if (s) void this.api.imageUrl(`/alumnos/${s.id}/foto`).then(url => this.setPreview(url));
    try { this.rooms.set(await this.api.get<Room[]>('/aulas')); } catch (e) { this.error.set(errorText(e)); }
  }

  pick(event: Event): void {
    const file = (event.target as HTMLInputElement).files?.[0] ?? null;
    this.foto = file;
    this.setPreview(file ? URL.createObjectURL(file) : null);
  }

  private setPreview(url: string | null): void {
    const previous = this.preview();
    if (previous) URL.revokeObjectURL(previous);
    this.preview.set(url);
  }

  async save(): Promise<void> {
    if (!this.form.aulaId) return this.error.set('Elige el aula.');
    this.busy.set(true);
    this.error.set('');
    const body = { ...this.form, cobroDesde: this.form.cobroDesde || null, fechaAlta: this.form.fechaAlta || null };
    try {
      const s = this.student();
      let id = s?.id ?? '';
      if (s) await this.api.put('/alumnos/' + s.id, body);
      else {
        const created = await this.api.post<{ id: string; acceso: StudentAccess }>('/alumnos', body);
        id = created.id;
      }
      let fotoError = '';
      if (this.foto) {
        try { await this.api.upload(`/alumnos/${id}/foto`, 'foto', this.foto); } catch (e) { fotoError = errorText(e); }
      }
      const portal = s ? '' : ' Entra al portal con su documento como usuario y contraseña.';
      this.ui.notify(fotoError ? `Estudiante guardado, pero la foto no se subió: ${fotoError}` : 'Estudiante guardado.' + portal);
      this.ui.paymentsChanged.update(n => n + 1);
      this.saved.emit(id);
    } catch (e) {
      this.error.set(errorText(e));
    } finally {
      this.busy.set(false);
    }
  }
}
