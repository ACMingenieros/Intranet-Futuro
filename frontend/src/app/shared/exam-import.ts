import { Component, inject, input, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Api, errorText } from '../core/api';
import { parseTable } from '../core/format';
import { ImportRow } from '../core/models';
import { Ui } from '../core/ui';
import { Modal } from './modal';

interface Line extends ImportRow { incluir: boolean; }

export function toAnswers(cells: string[]): string | null {
  const text = cells.map(c => c || '-').join('');
  return /^-*$/.test(text) ? null : text;
}

@Component({
  selector: 'app-exam-import',
  imports: [FormsModule, Modal],
  template: `
    <app-modal title="Importar alternativas marcadas" [wide]="true" (closed)="closed.emit()">
      @if (!lines()) {
        <ol class="steps">
          <li><button type="button" class="btn" (click)="template()">Descargar plantilla con los alumnos</button></li>
          <li>Formato: primera columna <b>DNI o nombre completo</b>; luego una columna por pregunta (P1 a P{{ questions() }}) con A, B, C, D, E o vacío.</li>
          <li><label class="field">Sube el archivo (.xlsx o .csv)<input type="file" accept=".xlsx,.csv,.txt" (change)="file($event)" [disabled]="busy()" /></label></li>
        </ol>
        <label class="field">…o pega las celdas desde Excel<textarea rows="5" name="pasted" [(ngModel)]="pasted" spellcheck="false" placeholder="70000001&#9;A&#9;C"></textarea></label>
        <div class="form-actions"><button type="button" class="btn btn-primary" [disabled]="busy() || !pasted.trim()" (click)="check(parse())">Revisar lo pegado</button></div>
      } @else {
        <p class="summary-line"><span class="tag green">{{ ready().length }} por importar</span><span class="tag amber">{{ overwrites() }} reemplazan respuestas</span><span class="tag" [class.red]="withErrors()">{{ withErrors() }} con error</span></p>
        <div class="table-wrap import-table"><table>
          <thead><tr><th>Importar</th><th>DNI o nombre</th><th>Alumno encontrado</th>@for (q of numbers(); track q) { <th>P{{ q }}</th> }<th>Observación</th><th></th></tr></thead>
          <tbody>
            @for (row of lines(); track row.fila; let i = $index) {
              <tr [class.row-error]="row.errores.length" [class.muted]="row.omitir">
                <td><input type="checkbox" [attr.aria-label]="'Importar fila ' + row.fila" [checked]="row.incluir && !row.errores.length && !row.omitir" [disabled]="!!row.errores.length || row.omitir" (change)="include(i, $any($event.target).checked)" /></td>
                <td><input class="cell-input wide" [attr.aria-label]="'DNI o nombre, fila ' + row.fila" [value]="row.identificador" (change)="edit(i, -1, $any($event.target).value)" /></td>
                <td>{{ row.alumno ?? '—' }}<small class="block">{{ row.aula }}</small></td>
                @for (q of numbers(); track q; let c = $index) { <td><input class="cell-input answer" maxlength="3" [attr.aria-label]="'Pregunta ' + q + ', fila ' + row.fila" [value]="row.respuestas[c]" (change)="edit(i, c, $any($event.target).value)" /></td> }
                <td>@for (e of row.errores; track e) { <small class="down block">{{ e }}</small> }
                  @if (!row.errores.length) { @if (row.omitir) { <small>Sin respuestas: no se importa</small> } @else if (row.anterior) { <small>{{ row.anterior === answers(row) ? 'Igual a lo guardado' : 'Reemplaza ' + row.anterior }}</small> } }</td>
                <td><button type="button" class="btn btn-link" (click)="drop(i)">Quitar</button></td>
              </tr>
            }
          </tbody>
        </table></div>
      }
      @if (error()) { <p class="form-error" role="alert">{{ error() }}</p> }
      @if (lines()) {
        <div class="form-actions">
          <button type="button" class="btn" (click)="lines.set(null); error.set('')">Elegir otro archivo</button>
          @if (withErrors()) { <button type="button" class="btn" [disabled]="busy()" (click)="dropErrors()">Quitar filas con error</button> }
          <button type="button" class="btn btn-primary" [disabled]="busy() || withErrors() > 0 || !ready().length" (click)="confirm()">Importar {{ ready().length }} fila(s)</button>
        </div>
      }
    </app-modal>
  `,
})
export class ExamImport {
  private readonly api = inject(Api);
  private readonly ui = inject(Ui);
  readonly exam = input.required<string>();
  readonly questions = input.required<number>();
  readonly closed = output<void>();
  readonly imported = output<void>();
  readonly lines = signal<Line[] | null>(null);
  readonly busy = signal(false);
  readonly error = signal('');
  pasted = '';

  numbers(): number[] { return Array.from({ length: this.questions() }, (_, i) => i + 1); }
  ready(): Line[] { return this.lines()?.filter(r => r.incluir && !r.omitir && !r.errores.length) ?? []; }
  withErrors(): number { return this.lines()?.filter(r => r.errores.length).length ?? 0; }
  overwrites(): number { return this.ready().filter(r => r.anterior && r.anterior !== this.answers(r)).length; }
  answers(row: ImportRow): string | null { return toAnswers(row.respuestas); }
  parse(): string[][] { return parseTable(this.pasted); }

  template(): void { void this.ui.run(() => this.api.download(`/mataderos/${this.exam()}/plantilla`)); }
  async file(event: Event): Promise<void> {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    if (!file) return;
    this.busy.set(true);
    this.error.set('');
    try { await this.check(await this.api.readTable(file)); }
    catch (e) { this.error.set(errorText(e)); }
    finally { input.value = ''; this.busy.set(false); }
  }
  async check(table: string[][], excluded = new Set<number>()): Promise<void> {
    this.busy.set(true);
    this.error.set('');
    try {
      const result = await this.api.post<{ filas: ImportRow[] }>(`/mataderos/${this.exam()}/revisar`, { filas: table });
      this.lines.set(result.filas.map((r, i) => ({ ...r, incluir: !excluded.has(i) })));
    } catch (e) { this.error.set(errorText(e)); }
    finally { this.busy.set(false); }
  }
  /** Reenvía la tabla corregida para que el servidor la revise otra vez. */
  private recheck(lines: Line[]): Promise<void> {
    if (!lines.length) { this.lines.set(null); return Promise.resolve(); }
    const header = ['DNI', ...this.numbers().map(q => 'P' + q)];
    const excluded = new Set(lines.flatMap((r, i) => r.incluir ? [] : [i]));
    return this.check([header, ...lines.map(r => [r.identificador, ...r.respuestas])], excluded);
  }
  include(index: number, value: boolean): void { this.lines.update(list => list!.map((r, i) => i === index ? { ...r, incluir: value } : r)); }
  edit(index: number, column: number, value: string): void {
    const lines = this.lines()!.map((r, i) => {
      if (i !== index) return r;
      if (column < 0) return { ...r, identificador: value.trim() };
      return { ...r, respuestas: r.respuestas.map((a, c) => c === column ? value.trim().toUpperCase() : a) };
    });
    void this.recheck(lines);
  }
  drop(index: number): void { void this.recheck(this.lines()!.filter((_, i) => i !== index)); }
  dropErrors(): void { void this.recheck(this.lines()!.filter(r => !r.errores.length)); }

  async confirm(): Promise<void> {
    const rows = this.ready();
    this.busy.set(true);
    this.error.set('');
    try {
      await this.api.put(`/mataderos/${this.exam()}/hojas`, {
        origen: 'IMPORTACION',
        hojas: rows.map(r => ({ alumnoId: r.alumnoId, respuestas: this.answers(r), version: r.version })),
      });
      this.ui.notify(`Se importaron ${rows.length} hoja(s)`);
      this.imported.emit();
    } catch (e) { this.error.set(errorText(e)); }
    finally { this.busy.set(false); }
  }
}
