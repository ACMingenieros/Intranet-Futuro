import { HttpErrorResponse } from '@angular/common/http';
import { Component, computed, effect, HostListener, inject, input, OnDestroy, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { CanDeactivateFn, Router, RouterLink } from '@angular/router';
import { Api, errorText } from '../core/api';
import { Auth } from '../core/auth';
import { fecha, matches, num, parseTable } from '../core/format';
import { ExamDetail, ExamStudent, SavedSheet } from '../core/models';
import { Ui } from '../core/ui';
import { ExamImport, toAnswers } from '../shared/exam-import';
import { Status } from '../shared/status';

export interface Row extends ExamStudent { cells: string[]; dirty: boolean; }
const IDLE_MS = 2500;
const LETTER = /^[A-E]$/;
const BLANK = /^[-_. ]?$/;

export function toCells(answers: string | null, length: number): string[] {
  return Array.from({ length }, (_, i) => { const c = answers?.[i] ?? ''; return c === '-' ? '' : c; });
}

@Component({
  selector: 'app-exam-detail',
  imports: [FormsModule, RouterLink, ExamImport, Status],
  template: `
    <a class="btn exam-back" routerLink="/mataderos"><svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="m15 18-6-6 6-6M9 12h12"/></svg>Volver a mataderos</a>
    @if (exam(); as m) {
      <div class="page-title"><div><h1>{{ m.titulo }}</h1><p><app-status [value]="m.estado" /> {{ date(m.fecha) }} · {{ m.preguntas.length }} pregunta(s) · {{ courses() }} · puntaje {{ maximum() }}</p></div>
        <div class="title-actions">
          @if (auth.can('MATADERO_GESTIONAR')) {
            <button type="button" class="btn" (click)="remove()">Eliminar</button>
            <a class="btn" [routerLink]="['/mataderos', m.id, 'editar']">Editar preguntas</a>
            <button type="button" class="btn" (click)="toggle()">{{ m.estado === 'ABIERTO' ? 'Cerrar' : 'Reabrir' }}</button>
          }
          @if (m.verNotas) { <button type="button" class="btn" (click)="export()">Exportar</button> }
          @if (m.puedeEditarRespuestas) { <button type="button" class="btn btn-primary" (click)="openImport()">Importar</button> }
        </div>
      </div>
      @if (!m.puedeEditarRespuestas) { <p class="info-strip">{{ m.estado === 'CERRADO' ? 'Matadero cerrado: solo el director o el superadministrador pueden cambiar respuestas.' : 'Tu usuario solo puede consultar.' }}</p> }
      @else if (!m.verNotas) { <p class="info-strip">Escribe la alternativa de cada pregunta (A–E, espacio = en blanco). Puedes pegar un bloque desde Excel. Las notas se muestran cuando el director cierre el matadero.</p> }
      @else { <p class="info-strip">Escribe la alternativa (A–E, espacio = en blanco) o pega un bloque desde Excel. Se guarda solo y cada cambio queda en el registro de actividad.</p> }
      <div class="filter-bar">
        <label class="field">Aula<select name="aula" [ngModel]="room()" (ngModelChange)="room.set($event); applyFilter()"><option value="">Todas</option>@for (r of rooms(); track r) { <option [value]="r">{{ r }}</option> }</select></label>
        <label class="field">Buscar<input type="search" name="q" [ngModel]="query()" (ngModelChange)="query.set($event); applyFilter()" placeholder="Nombre o DNI" /></label>
        <label class="check"><input type="checkbox" [checked]="pendingOnly()" (change)="pendingOnly.set($any($event.target).checked); applyFilter()" /> Solo sin registrar</label>
      </div>
      <p class="save-state" role="status">
        <span>{{ registered() }} de {{ rows().length }} hojas registradas@if (m.verNotas && average() !== null) { · promedio {{ average() }} }</span>
        @if (problem()) { <span class="down">{{ problem() }}</span><button type="button" class="btn" (click)="flush()">Reintentar</button><button type="button" class="btn" (click)="discard()">Descartar mis cambios</button> }
        @else if (saving()) { <span>Guardando…</span> }
        @else if (dirtyCount()) { <span>{{ dirtyCount() }} fila(s) sin guardar</span><button type="button" class="btn" (click)="flush()">Guardar ahora</button> }
        @else if (savedOnce()) { <span class="up">Todo guardado</span> }
      </p>
      <section class="surface"><div class="sheet-wrap"><table class="sheet">
        <thead>
          <tr><th class="sheet-index">#</th><th class="sheet-name">Alumno</th><th class="sheet-room">Aula</th>@for (q of m.preguntas; track $index) { <th [attr.title]="q.curso + (q.enunciado ? ': ' + q.enunciado : '')">P{{ $index + 1 }}<small>{{ q.curso }}</small><small>{{ n(q.puntos) }}@if (q.penalidad) { / −{{ n(q.penalidad) }} }</small></th> }@if (m.verNotas) { <th class="sheet-score">Nota</th> }</tr>
          @if (m.verClave) { <tr class="key-row"><th class="sheet-index"></th><th class="sheet-name">Clave</th><th class="sheet-room"></th>@for (q of m.preguntas; track $index) { <th>{{ q.correcta }}</th> }@if (m.verNotas) { <th class="sheet-score">{{ maximum() }}</th> }</tr> }
        </thead>
        <tbody>
          @for (row of visible(); track row.alumnoId; let r = $index) {
            <tr [class.unsaved]="row.dirty">
              <td class="sheet-index">{{ r + 1 }}</td><td class="sheet-name">{{ row.apellidos }}, {{ row.nombres }}</td><td class="sheet-room">{{ row.aula }}</td>
              @for (cell of row.cells; track $index; let c = $index) {
                <td class="sheet-cell">
                  @if (m.puedeEditarRespuestas) {
                    <input [id]="'c-' + r + '-' + c" [value]="cell" autocomplete="off" autocapitalize="characters" spellcheck="false" [attr.aria-label]="row.apellidos + ', pregunta ' + (c + 1)"
                      (focus)="focus(row, $event)" (input)="type(row, r, c, $event)" (keydown)="move(row, r, c, $event)" (paste)="paste(r, c, $event)" />
                  } @else { {{ cell || '·' }} }
                </td>
              }
              @if (m.verNotas) { <td class="sheet-score">{{ row.dirty ? '…' : n(row.nota) }}</td> }
            </tr>
          } @empty { <tr><td [attr.colspan]="m.preguntas.length + 4" class="empty">No hay alumnos con esos filtros.</td></tr> }
        </tbody>
      </table></div></section>
      @if (importing()) { <app-exam-import [exam]="m.id" [questions]="m.preguntas.length" (closed)="importing.set(false)" (imported)="importing.set(false); load()" /> }
    } @else if (error()) { <p class="form-error">{{ error() }}</p> } @else { <p class="empty">Cargando…</p> }
  `,
})
export class ExamDetailPage implements OnDestroy {
  readonly auth = inject(Auth);
  private readonly api = inject(Api);
  private readonly ui = inject(Ui);
  private readonly router = inject(Router);
  readonly id = input.required<string>();
  readonly date = fecha;
  readonly n = num;
  readonly exam = signal<ExamDetail | null>(null);
  readonly rows = signal<Row[]>([]);
  readonly error = signal('');
  readonly problem = signal('');
  readonly saving = signal(false);
  readonly savedOnce = signal(false);
  readonly importing = signal(false);
  readonly room = signal('');
  readonly query = signal('');
  readonly pendingOnly = signal(false);
  /** Filas visibles: se fijan al filtrar para que una fila no desaparezca mientras se escribe. */
  private readonly shown = signal<Set<string>>(new Set());
  readonly visible = computed(() => this.rows().filter(r => this.shown().has(r.alumnoId)));
  readonly rooms = computed(() => [...new Set(this.rows().map(r => r.aula))]);
  readonly dirtyCount = computed(() => this.rows().filter(r => r.dirty).length);
  readonly registered = computed(() => this.rows().filter(r => r.respuestas !== null).length);
  readonly average = computed(() => {
    const notes = this.rows().filter(r => r.respuestas !== null && r.nota !== null).map(r => r.nota!);
    return notes.length ? num(notes.reduce((a, b) => a + b, 0) / notes.length) : null;
  });
  readonly courses = computed(() => [...new Set(this.exam()?.preguntas.map(q => q.curso) ?? [])].join(', '));
  readonly maximum = computed(() => num(this.exam()?.preguntas.reduce((sum, q) => sum + (q.puntos ?? 0), 0) ?? 0));
  private timer?: ReturnType<typeof setTimeout>;
  private current?: Promise<boolean>;
  private currentRow = '';

  constructor() { effect(() => { this.id(); untracked(() => void this.load()); }); }
  ngOnDestroy(): void { clearTimeout(this.timer); }

  async load(): Promise<void> {
    try {
      const exam = await this.api.get<ExamDetail>('/mataderos/' + this.id());
      this.exam.set(exam);
      this.rows.set(exam.alumnos.map(a => ({ ...a, cells: toCells(a.respuestas, exam.preguntas.length), dirty: false })));
      this.error.set('');
      this.problem.set('');
      this.applyFilter();
    } catch (e) { this.error.set(errorText(e)); }
  }
  applyFilter(): void {
    this.shown.set(new Set(this.rows().filter(r => (!this.room() || r.aula === this.room())
      && (!this.pendingOnly() || (r.respuestas === null && !r.dirty))
      && matches(`${r.apellidos} ${r.nombres} ${r.dni}`, this.query().trim())).map(r => r.alumnoId)));
  }

  // ---------- Escritura en la cuadrícula ----------

  focus(row: Row, event: Event): void {
    (event.target as HTMLInputElement).select();
    const left = this.currentRow && this.currentRow !== row.alumnoId;
    this.currentRow = row.alumnoId;
    if (left && this.rows().some(r => r.dirty && r.alumnoId !== row.alumnoId)) void this.flush();
  }
  private set(changes: Map<string, string[]>): void {
    this.rows.update(rows => rows.map(r => {
      const cells = changes.get(r.alumnoId);
      return cells ? { ...r, cells, dirty: toAnswers(cells) !== r.respuestas } : r;
    }));
    clearTimeout(this.timer);
    this.problem.set('');
    this.timer = setTimeout(() => void this.flush(), IDLE_MS);
  }
  type(row: Row, r: number, c: number, event: Event): void {
    const input = event.target as HTMLInputElement;
    const typed = input.value.slice(-1).toUpperCase();
    const current = this.rows().find(x => x.alumnoId === row.alumnoId)!;
    if (!LETTER.test(typed) && !BLANK.test(typed)) { input.value = current.cells[c]; input.select(); return; }
    const value = LETTER.test(typed) ? typed : '';
    input.value = value;
    this.set(new Map([[row.alumnoId, current.cells.map((x, i) => i === c ? value : x)]]));
    // Borrar deja el cursor donde está; escribir avanza.
    if ((event as InputEvent).inputType?.startsWith('delete')) return;
    const last = c === current.cells.length - 1;
    this.go(last ? r + 1 : r, last ? 0 : c + 1);
  }
  move(row: Row, r: number, c: number, event: KeyboardEvent): void {
    const columns = row.cells.length;
    const target = { ArrowUp: [r - 1, c], ArrowDown: [r + 1, c], Enter: [r + 1, c],
      ArrowLeft: c ? [r, c - 1] : [r - 1, columns - 1], ArrowRight: c < columns - 1 ? [r, c + 1] : [r + 1, 0] }[event.key];
    if (!target) return;
    event.preventDefault();
    this.go(target[0], target[1]);
  }
  private go(r: number, c: number): void {
    const next = document.getElementById(`c-${r}-${c}`) as HTMLInputElement | null;
    if (next) { next.focus(); next.select(); }
    else (document.activeElement as HTMLInputElement | null)?.select?.();
  }
  paste(r: number, c: number, event: ClipboardEvent): void {
    event.preventDefault();
    const text = event.clipboardData?.getData('text') ?? '';
    let block = parseTable(text);
    if (!block.length) return;
    // «ABCD» escrito seguido se reparte entre las preguntas.
    if (block.length === 1 && block[0].length === 1 && /^[A-Ea-e-]+$/.test(block[0][0])) block = [block[0][0].split('')];
    const visible = this.visible();
    const changes = new Map<string, string[]>();
    let skipped = 0;
    // En un bloque con tabulaciones las celdas vacías se respetan por posición.
    if (text.includes('\t')) block = text.replace(/\r\n?/g, '\n').replace(/\n+$/, '').split('\n').map(line => line.split('\t').map(x => x.trim()));
    block.forEach((line, i) => {
      const row = visible[r + i];
      if (!row) { skipped += line.length; return; }
      const cells = [...row.cells];
      line.forEach((raw, j) => {
        const value = raw.toUpperCase();
        if (c + j >= cells.length || (!LETTER.test(value) && !BLANK.test(value))) skipped++;
        else cells[c + j] = LETTER.test(value) ? value : '';
      });
      changes.set(row.alumnoId, cells);
    });
    this.set(changes);
    if (skipped) this.ui.error(new Error(`Se omitieron ${skipped} celda(s) que no caben o no son alternativas. Revisa que pegaste solo las respuestas.`));
  }

  // ---------- Guardado ----------

  /** Guarda lo pendiente. Un solo envío a la vez. Devuelve true si no queda nada sin guardar. */
  async flush(): Promise<boolean> {
    clearTimeout(this.timer);
    if (this.current) {
      await this.current;
      if (this.problem()) return false;
    }
    if (!this.rows().some(r => r.dirty)) return true;
    this.current ??= this.send().finally(() => (this.current = undefined));
    const ok = await this.current;
    return ok && !this.rows().some(r => r.dirty);
  }
  private async send(): Promise<boolean> {
    const exam = this.exam();
    const batch = this.rows().filter(r => r.dirty);
    if (!exam || !batch.length) return true;
    this.saving.set(true);
    this.problem.set('');
    try {
      const saved = await this.api.put<unknown>(`/mataderos/${exam.id}/hojas`, {
        origen: 'MANUAL',
        hojas: batch.map(r => ({ alumnoId: r.alumnoId, respuestas: toAnswers(r.cells), version: r.version })),
      }) as unknown as SavedSheet[];
      const byId = new Map(saved.map(s => [s.alumnoId, s]));
      this.rows.update(rows => rows.map(r => {
        const s = byId.get(r.alumnoId);
        return s ? { ...r, respuestas: s.respuestas, version: s.version, nota: s.nota, dirty: toAnswers(r.cells) !== s.respuestas } : r;
      }));
      this.savedOnce.set(true);
      if (this.rows().some(r => r.dirty)) this.timer = setTimeout(() => void this.flush(), IDLE_MS);
      return true;
    } catch (e) {
      if (e instanceof HttpErrorResponse && e.status === 409) await this.resolveConflict(errorText(e));
      else this.problem.set('No se guardó: ' + errorText(e));
      return false;
    } finally {
      this.saving.set(false);
    }
  }
  /** Recarga y conserva lo escrito en las filas que nadie más cambió. */
  private async resolveConflict(message: string): Promise<void> {
    const mine = new Map(this.rows().filter(r => r.dirty).map(r => [r.alumnoId, r]));
    await this.load();
    let lost = 0;
    this.rows.update(rows => rows.map(r => {
      const local = mine.get(r.alumnoId);
      if (!local) return r;
      if (local.version !== r.version) { lost++; return r; }
      return { ...r, cells: local.cells, dirty: toAnswers(local.cells) !== r.respuestas };
    }));
    this.applyFilter();
    this.ui.error(new Error(`${message} Se cargó lo que está guardado${lost ? `; en ${lost} fila(s) tu cambio no se aplicó` : ''}.`));
    if (this.rows().some(r => r.dirty)) this.timer = setTimeout(() => void this.flush(), IDLE_MS);
  }
  async discard(): Promise<void> { clearTimeout(this.timer); await this.load(); }

  @HostListener('window:beforeunload', ['$event'])
  beforeUnload(event: BeforeUnloadEvent): void { if (this.dirtyCount()) event.preventDefault(); }

  // ---------- Acciones ----------

  async openImport(): Promise<void> { if (await this.flush()) this.importing.set(true); }
  async toggle(): Promise<void> {
    const m = this.exam()!;
    if (!await this.flush()) return;
    const close = m.estado === 'ABIERTO';
    if (await this.ui.ask(close ? 'Cerrar matadero' : 'Reabrir matadero', close
      ? 'Los auxiliares ya no podrán cambiar respuestas y verán las notas.'
      : 'Los auxiliares podrán volver a cambiar respuestas y dejarán de ver las notas.', { label: close ? 'Cerrar' : 'Reabrir' }) === null) return;
    if (await this.ui.run(() => this.api.post(`/mataderos/${m.id}/estado`, { estado: close ? 'CERRADO' : 'ABIERTO' }))) await this.load();
  }
  async remove(): Promise<void> {
    const m = this.exam()!;
    if (await this.ui.ask('Eliminar matadero', `«${m.titulo}» y sus ${this.registered()} hoja(s) de respuestas. El registro de actividad conserva una copia.`, { label: 'Eliminar', danger: true }) === null) return;
    clearTimeout(this.timer);
    if (await this.ui.run(() => this.api.delete('/mataderos/' + m.id), 'Matadero eliminado')) {
      this.rows.set([]);
      void this.router.navigateByUrl('/mataderos');
    }
  }
  async export(): Promise<void> {
    if (!await this.flush()) return;
    const day = this.exam()!.fecha;
    await this.ui.run(() => this.api.download('/exportar/resultados', { desde: day, hasta: day }), 'Archivo descargado');
  }
}

export const leaveGrid: CanDeactivateFn<ExamDetailPage> = async page => {
  const ui = inject(Ui), auth = inject(Auth);
  if (!auth.me() || await page.flush()) return true;
  return await ui.ask('Cambios sin guardar', 'Hay respuestas que no se pudieron guardar. Si sales, se pierden.', { label: 'Salir igual', danger: true }) !== null;
};
