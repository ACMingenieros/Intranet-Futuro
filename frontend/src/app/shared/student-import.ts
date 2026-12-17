import { Component, inject, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Api, errorText } from '../core/api';
import { parseTable } from '../core/format';
import { StudentAccess } from '../core/models';
import { Ui } from '../core/ui';
import { Modal } from './modal';

interface Checked { fila: number; celdas: string[]; dni: string; accion: 'NUEVO' | 'ACTUALIZA' | 'SIN_CAMBIOS' | 'ERROR'; errores: string[]; }
interface Review { titulos: string[]; filas: Checked[]; errores: number; creados: number; actualizados: number; accesos?: StudentAccess[]; }
const ACTIONS = { NUEVO: 'Nuevo', ACTUALIZA: 'Actualiza', SIN_CAMBIOS: 'Sin cambios', ERROR: 'Error' };
const SHOWN = 300;

@Component({
  selector: 'app-student-import',
  imports: [FormsModule, Modal],
  template: `
    <app-modal title="Importar estudiantes" [wide]="true" (closed)="closed.emit()">
      @if (!review()) {
        <div class="exam-import-intro"><div><p>Agrega o actualiza varios estudiantes en una sola importación.</p><small>Revisa primero el formato y los datos antes de confirmarlos.</small></div><span class="exam-question-count">Excel o CSV</span></div>
        <div class="exam-import-grid">
          <section class="exam-import-card"><div class="exam-import-card-heading"><span class="exam-step">1</span><div><h3>Descarga la plantilla</h3><p>Incluye las columnas y aulas con sus nombres válidos.</p></div></div><button type="button" class="btn" (click)="template()">Descargar plantilla</button></section>
          <section class="exam-import-card"><div class="exam-import-card-heading"><span class="exam-step">2</span><div><h3>Completa y sube el archivo</h3><p>Las celdas vacías de estudiantes existentes conservan sus datos.</p></div></div><label class="btn exam-import-file">{{ busy() ? 'Leyendo archivo…' : 'Seleccionar archivo' }}<input type="file" accept=".xlsx,.csv,.txt" (change)="file($event)" [disabled]="busy()" /></label>@if (fileName()) { <small class="exam-file-name" [title]="fileName()">{{ fileName() }}</small> }</section>
        </div>
        <div class="exam-import-divider"><span>O pega las celdas copiadas desde Excel</span></div>
        <label class="field exam-paste-field">Datos de estudiantes<textarea rows="4" name="pasted" [(ngModel)]="pasted" spellcheck="false" placeholder="Tipo de documento&#9;Número&#9;Nombres&#9;Apellidos"></textarea><small>Pega también la fila de títulos para identificar cada columna correctamente.</small></label>
        <div class="form-actions exam-import-actions"><button type="button" class="btn btn-primary" [disabled]="busy() || !pasted.trim()" (click)="usePasted()">{{ busy() ? 'Revisando…' : 'Revisar datos pegados' }}</button></div>
      } @else {
        <div class="exam-import-summary"><div><strong>{{ review()!.filas.length }}</strong><span>filas revisadas</span></div><div class="good"><strong>{{ count('NUEVO') }}</strong><span>nuevos</span></div><div class="warning"><strong>{{ count('ACTUALIZA') }}</strong><span>se actualizan</span></div><div [class.bad]="review()!.errores"><strong>{{ review()!.errores }}</strong><span>con error</span></div></div>
        <label class="check student-import-error-filter"><input type="checkbox" [checked]="onlyErrors()" (change)="onlyErrors.set($any($event.target).checked)" /> Mostrar solo filas con error</label>
        <div class="table-wrap import-table"><table>
          <thead><tr><th>Fila</th><th>Resultado</th>@for (t of review()!.titulos; track $index) { <th>{{ t }}</th> }<th></th></tr></thead>
          <tbody>
            @for (row of visible(); track row.fila) {
              <tr [class.row-error]="row.errores.length">
                <td>{{ row.fila }}</td>
                <td><span class="tag" [class.red]="row.accion === 'ERROR'" [class.green]="row.accion === 'NUEVO'" [class.amber]="row.accion === 'ACTUALIZA'">{{ actions[row.accion] }}</span>@for (e of row.errores; track e) { <small class="down block">{{ e }}</small> }</td>
                @for (t of review()!.titulos; track $index; let c = $index) { <td><input class="cell-input" [attr.aria-label]="t + ', fila ' + row.fila" [value]="table[row.fila - 1]?.[c] ?? ''" (change)="edit(row.fila - 1, c, $any($event.target).value)" /></td> }
                <td><button type="button" class="btn btn-link" (click)="drop(row.fila - 1)">Quitar</button></td>
              </tr>
            }
          </tbody>
        </table></div>
        @if (hidden()) { <p class="hint">Se muestran {{ visible().length }} filas; hay {{ hidden() }} más. Todas se importan.</p> }
      }
      @if (error()) { <p class="form-error" role="alert">{{ error() }}</p> }
      @if (review()) {
        <div class="form-actions">
          <button type="button" class="btn" (click)="reset()">Elegir otro archivo</button>
          @if (dirty()) { <button type="button" class="btn btn-primary" [disabled]="busy()" (click)="check()">Volver a revisar</button> }
          @else { <button type="button" class="btn btn-primary" [disabled]="busy() || review()!.errores > 0 || !(count('NUEVO') + count('ACTUALIZA'))" (click)="confirm()">Importar {{ count('NUEVO') + count('ACTUALIZA') }} estudiante(s)</button> }
        </div>
      }
    </app-modal>
  `,
})
export class StudentImport {
  private readonly api = inject(Api);
  private readonly ui = inject(Ui);
  readonly closed = output<void>();
  readonly imported = output<void>();
  readonly review = signal<Review | null>(null);
  readonly busy = signal(false);
  readonly error = signal('');
  readonly dirty = signal(false);
  readonly onlyErrors = signal(false);
  readonly fileName = signal('');
  readonly actions = ACTIONS;
  table: string[][] = [];
  pasted = '';

  count(action: Checked['accion']): number { return this.review()?.filas.filter(r => r.accion === action).length ?? 0; }
  private filtered(): Checked[] {
    const rows = this.review()?.filas ?? [];
    if (this.onlyErrors()) return rows.filter(r => r.errores.length);
    return [...rows].sort((a, b) => Number(!!b.errores.length) - Number(!!a.errores.length));
  }
  visible(): Checked[] { return this.filtered().slice(0, SHOWN); }
  hidden(): number { return Math.max(0, this.filtered().length - SHOWN); }

  template(): void { void this.ui.run(() => this.api.download('/importar/alumnos/plantilla')); }
  async file(event: Event): Promise<void> {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    if (!file) return;
    this.fileName.set(file.name);
    this.busy.set(true);
    this.error.set('');
    try {
      this.table = await this.api.readTable(file);
      await this.check();
    } catch (e) {
      this.error.set(errorText(e));
    } finally {
      input.value = '';
      this.busy.set(false);
    }
  }
  usePasted(): void { this.table = parseTable(this.pasted); void this.check(); }
  edit(row: number, column: number, value: string): void {
    const cells = this.table[row];
    while (cells.length <= column) cells.push('');
    cells[column] = value.trim();
    this.dirty.set(true);
  }
  drop(row: number): void { this.table.splice(row, 1); void this.check(); }
  reset(): void { this.review.set(null); this.table = []; this.error.set(''); this.dirty.set(false); this.fileName.set(''); this.onlyErrors.set(false); }

  async check(): Promise<void> {
    this.busy.set(true);
    this.error.set('');
    try {
      this.review.set(await this.api.post<Review>('/importar/alumnos', { filas: this.table, confirmar: false }));
      this.dirty.set(false);
    } catch (e) {
      this.error.set(errorText(e));
      if (this.table.length < 2) this.review.set(null);
    } finally {
      this.busy.set(false);
    }
  }
  async confirm(): Promise<void> {
    this.busy.set(true);
    this.error.set('');
    try {
      const done = await this.api.post<Review>('/importar/alumnos', { filas: this.table, confirmar: true });
      const portal = done.creados ? '. Los nuevos entran al portal con su documento como usuario y contraseña' : '';
      this.ui.notify(`Importación lista: ${done.creados} nuevos y ${done.actualizados} actualizados${portal}`);
      this.ui.paymentsChanged.update(n => n + 1);
      this.imported.emit();
    } catch (e) {
      this.error.set(errorText(e));
    } finally {
      this.busy.set(false);
    }
  }
}
