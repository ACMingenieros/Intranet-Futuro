import { Component, computed, inject, input, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { Api, errorText } from '../core/api';
import { num, parseTable, today } from '../core/format';
import { Course, ExamDetail, Room } from '../core/models';
import { Ui } from '../core/ui';
import { Modal } from '../shared/modal';

interface Draft { cursoId: string; correcta: string; puntos: number | null; penalidad: number | null; enunciado: string; }
interface ImportDraft extends Draft { courseName: string; line: number; error: string; }
const MAX = 50;

@Component({
  selector: 'app-exam-editor',
  imports: [FormsModule, RouterLink, Modal],
  template: `
    <a class="btn exam-back" [routerLink]="id() ? ['/mataderos', id()] : ['/mataderos']"><svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="m15 18-6-6 6-6M9 12h12"/></svg>Volver a mataderos</a>
    <div class="page-title"><div><h1>{{ id() ? 'Editar matadero' : 'Nuevo matadero' }}</h1></div></div>
    @if (ready()) {
      <form class="form" (ngSubmit)="save()">
        <section class="surface padded">
          <div class="form-row">
            <label class="field">Fecha<input type="date" name="fecha" [(ngModel)]="date" required /></label>
            <label class="field grow">Título (opcional: se arma con la fecha y los cursos)<input name="titulo" [(ngModel)]="title" maxlength="160" /></label>
          </div>
          <fieldset><legend>Aulas que lo rinden (si no marcas ninguna, son todas)</legend>
            <div class="check-list">@for (r of rooms(); track r.id) { <label class="check"><input type="checkbox" [checked]="chosen().includes(r.id)" (change)="toggleRoom(r.id)" /> {{ r.nombre }}</label> }</div>
          </fieldset>
        </section>
        <section class="surface padded">
          <div class="section-heading flush"><div><h2>Preguntas ({{ questions.length }})</h2><p>Puntaje máximo: {{ total() }}</p></div></div>
          @if (!locked()) { <div class="exam-question-import"><div><strong>¿Ya tienes las preguntas en Excel?</strong><p>Importa varias preguntas en un solo paso con Curso, Enunciado y Respuesta correcta.</p></div><button type="button" class="btn" (click)="questionImportOpen.set(true)">Importar preguntas</button></div> }
          @if (locked()) { <p class="info-strip">Ya hay respuestas registradas: no puedes cambiar la cantidad de preguntas. Si corriges la clave, los puntos o la penalidad, todas las notas se recalculan y queda anotado.</p> }
          <div class="apply-all">
            <label class="field">Puntos para todas<input type="number" name="allPoints" [(ngModel)]="allPoints" min="0" max="1000" step="0.01" /></label>
            <label class="field">Resta por error, para todas<input type="number" name="allPenalty" [(ngModel)]="allPenalty" min="0" max="1000" step="0.01" /></label>
            <button type="button" class="btn" (click)="applyAll()">Aplicar</button>
          </div>
          @for (q of questions; track q; let i = $index) {
            <fieldset class="question">
              <legend>Pregunta {{ i + 1 }}</legend>
              <div class="question-row">
                <label class="field grow">Curso<select [name]="'curso' + i" [(ngModel)]="q.cursoId" required><option value="">Elige…</option>@for (c of courses(); track c.id) { @if (c.activo || c.id === q.cursoId) { <option [value]="c.id">{{ c.nombre }}</option> } }</select></label>
                <div class="field"><span [id]="'key' + i">Respuesta correcta</span><div class="options" role="radiogroup" [attr.aria-labelledby]="'key' + i">@for (o of options; track o) { <button type="button" role="radio" [attr.aria-checked]="q.correcta === o" (click)="q.correcta = o">{{ o }}</button> }</div></div>
                <label class="field small">Puntos<input type="number" [name]="'puntos' + i" [(ngModel)]="q.puntos" min="0" max="1000" step="0.01" required /></label>
                <label class="field small">Resta por error<input type="number" [name]="'penalidad' + i" [(ngModel)]="q.penalidad" min="0" max="1000" step="0.01" /></label>
                @if (!locked() && questions.length > 1) { <button type="button" class="btn btn-link" (click)="remove(i)">Quitar</button> }
              </div>
              <label class="field">Enunciado (opcional)<textarea [name]="'enunciado' + i" [(ngModel)]="q.enunciado" rows="2" maxlength="1000"></textarea></label>
            </fieldset>
          }
          @if (!locked() && questions.length < max) { <button type="button" class="btn" (click)="add()">Agregar pregunta</button> }
          <p class="hint">Nota = puntos de las correctas − resta de las erradas. En blanco no suma ni resta. Si la resta supera a los aciertos, la nota sale negativa; deja la resta en 0 si no quieres penalidad.</p>
        </section>
        @if (error()) { <p class="form-error" role="alert">{{ error() }}</p> }
        <div class="form-actions"><a class="btn" [routerLink]="id() ? ['/mataderos', id()] : ['/mataderos']">Cancelar</a><button type="submit" class="btn btn-primary" [disabled]="busy()">Guardar matadero</button></div>
      </form>
      @if (questionImportOpen()) {
        <app-modal title="Importar preguntas" [wide]="true" (closed)="questionImportOpen.set(false)">
          @if (!importPreview().length) {
            <div class="exam-import-intro"><div><p>Carga las preguntas que formarán parte de este matadero.</p><small>Elige un archivo Excel o pega las celdas. Se asignará 1 punto y 0 de penalidad a cada pregunta.</small></div></div>
            <div class="exam-import-grid">
              <section class="exam-import-card"><div class="exam-import-card-heading"><span class="exam-step">1</span><div><h3>Descarga el formato</h3><p>Incluye las columnas Curso, Enunciado y Respuesta correcta.</p></div></div><button type="button" class="btn" (click)="downloadQuestionTemplate()">Descargar formato Excel</button></section>
              <section class="exam-import-card"><div class="exam-import-card-heading"><span class="exam-step">2</span><div><h3>Selecciona tu archivo</h3><p>Sube un archivo .xlsx con las preguntas completas.</p></div></div><label class="btn exam-import-file">{{ importBusy() ? 'Leyendo archivo…' : 'Elegir archivo Excel' }}<input type="file" accept=".xlsx" (change)="questionFile($event)" [disabled]="importBusy()" /></label>@if (fileName()) { <small class="exam-file-name" [title]="fileName()">{{ fileName() }}</small> }</section>
            </div>
            <div class="exam-import-divider"><span>O pega las celdas desde Excel</span></div>
            <label class="field exam-paste-field">Preguntas copiadas<textarea rows="4" name="pastedQuestions" [(ngModel)]="pastedQuestions" spellcheck="false" placeholder="Curso&#9;Enunciado&#9;Respuesta correcta&#10;Álgebra&#9;Ejemplo de pregunta&#9;A"></textarea><small>Orden de columnas: Curso, Enunciado y respuesta correcta (A–E). Puedes incluir encabezados.</small></label>
            <div class="form-actions exam-import-actions"><button type="button" class="btn btn-primary" [disabled]="importBusy() || !pastedQuestions.trim()" (click)="checkQuestionTable(parseQuestions())">{{ importBusy() ? 'Revisando…' : 'Revisar preguntas pegadas' }}</button></div>
          } @else {
            <div class="exam-import-summary"><div><strong>{{ importPreview().length }}</strong><span>filas detectadas</span></div><div class="good"><strong>{{ importReady().length }}</strong><span>listas para agregar</span></div><div class="bad"><strong>{{ importPreview().length - importReady().length }}</strong><span>con observaciones</span></div><div><strong>{{ questions.length + importReady().length }}/{{ max }}</strong><span>preguntas en total</span></div></div>
            <div class="exam-import-preview"><div class="section-heading"><div><strong>Revisa antes de agregar</strong><p>Las filas con observaciones no se incluirán.</p></div></div>
              <div class="table-wrap"><table><thead><tr><th>Curso</th><th>Enunciado</th><th>Correcta</th><th>Revisión</th></tr></thead><tbody>@for (row of importPreview(); track row.line) { <tr><td>{{ row.courseName || '—' }}</td><td>{{ row.enunciado || '—' }}</td><td>{{ row.correcta || '—' }}</td><td>{{ row.error || 'Lista' }}</td></tr> }</tbody></table></div>
            </div>
            @if (importError()) { <p class="form-error" role="alert">{{ importError() }}</p> }
            <div class="form-actions exam-import-actions"><button type="button" class="btn" (click)="importPreview.set([]); importError.set(''); fileName.set('')">Elegir otro archivo</button><button type="button" class="btn btn-primary" [disabled]="!importReady().length" (click)="appendImported()">Agregar {{ importReady().length }} pregunta(s)</button></div>
          }
          @if (importError() && !importPreview().length) { <p class="form-error" role="alert">{{ importError() }}</p> }
        </app-modal>
      }
    } @else if (error()) { <p class="form-error">{{ error() }}</p> } @else { <p class="empty">Cargando…</p> }
  `,
})
export class ExamEditorPage implements OnInit {
  private readonly api = inject(Api);
  private readonly ui = inject(Ui);
  private readonly router = inject(Router);
  readonly id = input<string>();
  readonly options = ['A', 'B', 'C', 'D', 'E'];
  readonly max = MAX;
  readonly ready = signal(false);
  readonly busy = signal(false);
  readonly error = signal('');
  readonly locked = signal(false);
  readonly importBusy = signal(false);
  readonly importError = signal('');
  readonly importPreview = signal<ImportDraft[]>([]);
  readonly fileName = signal('');
  readonly questionImportOpen = signal(false);
  readonly courses = signal<Course[]>([]);
  readonly rooms = signal<Room[]>([]);
  readonly chosen = signal<string[]>([]);
  date = today();
  title = '';
  allPoints: number | null = null;
  allPenalty: number | null = null;
  pastedQuestions = '';
  questions: Draft[] = [this.blank(), this.blank()];

  total(): string { return num(this.questions.reduce((sum, q) => sum + (Number(q.puntos) || 0), 0)); }
  importReady(): ImportDraft[] { return this.importPreview().filter(row => !row.error); }
  parseQuestions(): string[][] { return parseTable(this.pastedQuestions); }
  downloadQuestionTemplate(): void { void this.ui.run(() => this.api.download('/mataderos/plantilla-preguntas')); }
  private blank(from?: Draft): Draft {
    return { cursoId: from?.cursoId ?? '', correcta: '', puntos: from?.puntos ?? 1, penalidad: from?.penalidad ?? 0, enunciado: '' };
  }

  async ngOnInit(): Promise<void> {
    try {
      const [courses, rooms] = await Promise.all([this.api.get<Course[]>('/cursos'), this.api.get<Room[]>('/aulas')]);
      this.courses.set(courses);
      const id = this.id();
      let target: string[] = [];
      if (id) {
        const exam = await this.api.get<ExamDetail>('/mataderos/' + id);
        this.date = exam.fecha;
        this.title = exam.titulo;
        target = exam.aulaIds;
        this.questions = exam.preguntas.map(q => ({ cursoId: q.cursoId, correcta: q.correcta ?? '', puntos: q.puntos, penalidad: q.penalidad, enunciado: q.enunciado ?? '' }));
        this.locked.set(exam.alumnos.some(a => a.respuestas !== null));
      }
      this.rooms.set(rooms.filter(r => r.activa || target.includes(r.id)));
      this.chosen.set(target);
      this.ready.set(true);
    } catch (e) { this.error.set(errorText(e)); }
  }
  toggleRoom(id: string): void { this.chosen.update(list => list.includes(id) ? list.filter(x => x !== id) : [...list, id]); }
  add(): void { this.questions = [...this.questions, this.blank(this.questions[this.questions.length - 1])]; }
  remove(index: number): void { this.questions = this.questions.filter((_, i) => i !== index); }
  async questionFile(event: Event): Promise<void> {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    if (!file) return;
    this.fileName.set(file.name);
    this.importBusy.set(true); this.importError.set(''); this.importPreview.set([]);
    try {
      const table = await this.api.readTable(file);
      this.checkQuestionTable(table);
    } catch (e) { this.importError.set(errorText(e)); }
    finally { this.importBusy.set(false); input.value = ''; }
  }
  checkQuestionTable(table: string[][]): void {
    this.importError.set(''); this.importPreview.set([]);
    try {
      if (!table.length) throw new Error('El archivo no contiene filas.');
      const normalize = (value: string) => value.normalize('NFD').replace(/[\u0300-\u036f]/g, '').trim().toLowerCase();
      const first = table[0].map(normalize);
      const hasHeader = first.some(cell => ['curso', 'enunciado', 'respuesta correcta', 'correcta'].includes(cell));
      let indexes = { course: 0, prompt: 1, answer: 2 };
      if (hasHeader) {
        const answerIndex = first.findIndex(cell => ['respuesta correcta', 'correcta', 'respuesta'].includes(cell));
        indexes = { course: first.indexOf('curso'), prompt: first.indexOf('enunciado'), answer: answerIndex };
        if (indexes.course < 0 || indexes.prompt < 0 || indexes.answer < 0) throw new Error('La primera fila debe tener los encabezados Curso, Enunciado y Respuesta correcta.');
      }
      const lines = table.slice(hasHeader ? 1 : 0).map((cells, index): ImportDraft => {
        const courseName = (cells[indexes.course] ?? '').trim();
        const enunciado = (cells[indexes.prompt] ?? '').trim();
        const correcta = (cells[indexes.answer] ?? '').trim().toUpperCase();
        const course = this.courses().find(item => normalize(item.nombre) === normalize(courseName));
        const errors = [!course ? 'Curso no encontrado' : '', !enunciado ? 'Falta el enunciado' : '', !/^[A-E]$/.test(correcta) ? 'Respuesta correcta debe ser A, B, C, D o E' : ''].filter(Boolean);
        return { line: index + 1 + (hasHeader ? 1 : 0), courseName, cursoId: course?.id ?? '', enunciado, correcta, puntos: 1, penalidad: 0, error: errors.join(' · ') };
      }).filter(row => row.courseName || row.enunciado || row.correcta);
      if (!lines.length) throw new Error('No se encontraron preguntas debajo de los encabezados.');
      this.importPreview.set(lines);
    } catch (e) { this.importError.set(errorText(e)); }
  }
  appendImported(): void {
    const ready = this.importReady();
    if (this.questions.length + ready.length > this.max) { this.importError.set(`Solo puedes registrar hasta ${this.max} preguntas.`); return; }
    const emptyDrafts = this.questions.every(q => !q.cursoId && !q.correcta && !q.enunciado);
    this.questions = [...(emptyDrafts ? [] : this.questions), ...ready.map(({ cursoId, correcta, enunciado, puntos, penalidad }) => ({ cursoId, correcta, enunciado, puntos, penalidad }))];
    this.importPreview.set([]); this.importError.set(''); this.pastedQuestions = ''; this.fileName.set(''); this.questionImportOpen.set(false);
  }
  applyAll(): void {
    for (const q of this.questions) {
      if (this.allPoints !== null) q.puntos = this.allPoints;
      if (this.allPenalty !== null) q.penalidad = this.allPenalty;
    }
  }
  async save(): Promise<void> {
    const missing = this.questions.findIndex(q => !q.cursoId || !q.correcta || q.puntos === null);
    if (missing >= 0) return this.error.set(`Pregunta ${missing + 1}: falta el curso, la respuesta correcta o los puntos.`);
    this.busy.set(true);
    this.error.set('');
    const body = { fecha: this.date || null, titulo: this.title, aulaIds: this.chosen(), preguntas: this.questions };
    try {
      let id = this.id();
      if (id) await this.api.put('/mataderos/' + id, body);
      else id = (await this.api.post<{ id: string }>('/mataderos', body)).id;
      this.ui.notify('Matadero guardado');
      await this.router.navigate(['/mataderos', id]);
    } catch (e) { this.error.set(errorText(e)); } finally { this.busy.set(false); }
  }
}
