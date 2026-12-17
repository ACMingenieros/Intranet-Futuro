import { Component, inject, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Api, errorText } from '../core/api';
import { parseTable } from '../core/format';
import { Ui } from '../core/ui';
import { Modal } from './modal';

interface Checked { fila: number; celdas: string[]; dni: string; accion: 'NUEVO' | 'VINCULA' | 'SIN_CAMBIOS' | 'ERROR'; errores: string[]; }
interface Review { titulos: string[]; filas: Checked[]; errores: number; nuevos: number; vinculados: number; sinCambios: number; }
const ACTIONS = { NUEVO: 'Nuevo apoderado', VINCULA: 'Vincula hijo', SIN_CAMBIOS: 'Ya vinculado', ERROR: 'Error' };

@Component({
  selector: 'app-guardian-import',
  imports: [FormsModule, Modal],
  template: `
    <app-modal title="Importar apoderados" [wide]="true" (closed)="closed.emit()">
      @if (!review()) {
        <div class="exam-import-intro"><div><p>Importa apoderados y vincúlalos con sus hijos.</p><small>La columna <b>DNI del estudiante</b> identifica al hijo. Una fila representa una vinculación.</small></div><span class="exam-question-count">Excel o CSV</span></div>
        <div class="exam-import-note"><strong>Para vincular varios hijos</strong><span>Repite los datos del apoderado en cada fila y coloca el DNI de cada hijo. Usa el mismo DNI de apoderado para agrupar sus vínculos.</span></div>
        <div class="exam-import-grid">
          <section class="exam-import-card"><div class="exam-import-card-heading"><span class="exam-step">1</span><div><h3>Descarga la plantilla</h3><p>Trae las columnas para los datos del apoderado y el DNI del estudiante.</p></div></div><button type="button" class="btn" (click)="template()">Descargar plantilla</button></section>
          <section class="exam-import-card"><div class="exam-import-card-heading"><span class="exam-step">2</span><div><h3>Completa y sube el archivo</h3><p>Guarda los datos como .xlsx o .csv.</p></div></div><label class="btn exam-import-file">{{ busy() ? 'Leyendo archivo…' : 'Seleccionar archivo' }}<input type="file" accept=".xlsx,.csv,.txt" (change)="file($event)" [disabled]="busy()" /></label>@if (fileName()) { <small class="exam-file-name" [title]="fileName()">{{ fileName() }}</small> }</section>
        </div>
        <div class="exam-import-divider"><span>O pega las celdas desde Excel</span></div>
        <label class="field exam-paste-field">Datos de apoderados<textarea rows="4" name="pasted" [(ngModel)]="pasted" spellcheck="false" placeholder="DNI apoderado&#9;Nombres apoderado&#9;Apellidos apoderado&#9;Teléfono&#9;Parentesco&#9;DNI del estudiante"></textarea><small>Incluye los títulos de columnas. El DNI del estudiante es obligatorio para encontrar y vincular al hijo.</small></label>
        <div class="form-actions exam-import-actions"><button type="button" class="btn btn-primary" [disabled]="busy() || !pasted.trim()" (click)="usePasted()">{{ busy() ? 'Revisando…' : 'Revisar datos pegados' }}</button></div>
      } @else {
        <div class="exam-import-summary"><div><strong>{{ review()!.filas.length }}</strong><span>vínculos revisados</span></div><div class="good"><strong>{{ review()!.nuevos }}</strong><span>apoderados nuevos</span></div><div class="warning"><strong>{{ review()!.vinculados }}</strong><span>hijos por vincular</span></div><div [class.bad]="review()!.errores"><strong>{{ review()!.errores }}</strong><span>con error</span></div></div>
        <div class="table-wrap import-table"><table><thead><tr><th>Fila</th><th>Resultado</th>@for (title of review()!.titulos; track $index) { <th>{{ title }}</th> }<th></th></tr></thead><tbody>
          @for (row of visible(); track row.fila) { <tr [class.row-error]="row.errores.length"><td>{{ row.fila }}</td><td><span class="tag" [class.red]="row.accion === 'ERROR'" [class.green]="row.accion === 'NUEVO'" [class.amber]="row.accion === 'VINCULA'">{{ actions[row.accion] }}</span>@for (e of row.errores; track e) { <small class="down block">{{ e }}</small> }</td>
            @for (title of review()!.titulos; track $index; let c = $index) { <td><input class="cell-input" [attr.aria-label]="title + ', fila ' + row.fila" [value]="table[row.fila - 1]?.[c] ?? ''" (change)="edit(row.fila - 1, c, $any($event.target).value)" /></td> }<td><button type="button" class="btn btn-link" (click)="drop(row.fila - 1)">Quitar</button></td></tr> }
        </tbody></table></div>
        @if (dirty()) { <p class="hint">Editaste datos; vuelve a revisar para validar de nuevo los DNI y las vinculaciones.</p> }
      }
      @if (error()) { <p class="form-error" role="alert">{{ error() }}</p> }
      @if (review()) { <div class="form-actions exam-import-actions"><button type="button" class="btn" (click)="reset()">Elegir otro archivo</button>@if (dirty()) { <button type="button" class="btn btn-primary" [disabled]="busy()" (click)="check()">Volver a revisar</button> } @else { <button type="button" class="btn btn-primary" [disabled]="busy() || review()!.errores > 0 || !(review()!.nuevos + review()!.vinculados)" (click)="confirm()">Importar apoderados</button> }</div> }
    </app-modal>
  `,
})
export class GuardianImport {
  private readonly api = inject(Api);
  private readonly ui = inject(Ui);
  readonly closed = output<void>();
  readonly imported = output<void>();
  readonly review = signal<Review | null>(null);
  readonly busy = signal(false);
  readonly error = signal('');
  readonly dirty = signal(false);
  readonly fileName = signal('');
  readonly actions = ACTIONS;
  table: string[][] = [];
  pasted = '';

  visible(): Checked[] { return (this.review()?.filas ?? []).slice(0, 300); }
  template(): void { void this.ui.run(() => this.api.download('/importar/apoderados/plantilla')); }
  async file(event: Event): Promise<void> {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    if (!file) return;
    this.fileName.set(file.name); this.busy.set(true); this.error.set('');
    try { this.table = await this.api.readTable(file); await this.check(); }
    catch (e) { this.error.set(errorText(e)); }
    finally { input.value = ''; this.busy.set(false); }
  }
  usePasted(): void { this.table = parseTable(this.pasted); void this.check(); }
  edit(row: number, column: number, value: string): void {
    const cells = this.table[row];
    while (cells.length <= column) cells.push('');
    cells[column] = value.trim(); this.dirty.set(true);
  }
  drop(row: number): void { this.table.splice(row, 1); void this.check(); }
  reset(): void { this.review.set(null); this.table = []; this.error.set(''); this.dirty.set(false); this.fileName.set(''); }
  async check(): Promise<void> {
    this.busy.set(true); this.error.set('');
    try { this.review.set(await this.api.post<Review>('/importar/apoderados', { filas: this.table, confirmar: false })); this.dirty.set(false); }
    catch (e) { this.error.set(errorText(e)); if (this.table.length < 2) this.review.set(null); }
    finally { this.busy.set(false); }
  }
  async confirm(): Promise<void> {
    this.busy.set(true); this.error.set('');
    try {
      const result = await this.api.post<Review>('/importar/apoderados', { filas: this.table, confirmar: true });
      this.ui.notify(`Importación lista: ${result.nuevos} apoderados nuevos y ${result.vinculados} hijos vinculados`);
      this.imported.emit();
    } catch (e) { this.error.set(errorText(e)); }
    finally { this.busy.set(false); }
  }
}
