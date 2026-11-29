import { Component, computed, inject, input, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { Api, errorText } from '../core/api';
import { num, today } from '../core/format';
import { Course, ExamDetail, Room } from '../core/models';
import { Ui } from '../core/ui';

interface Draft { cursoId: string; correcta: string; puntos: number | null; penalidad: number | null; enunciado: string; }
const MAX = 50;

@Component({
  selector: 'app-exam-editor',
  imports: [FormsModule, RouterLink],
  template: `
    <p><a [routerLink]="id() ? ['/mataderos', id()] : ['/mataderos']">‹ Volver</a></p>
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
  readonly courses = signal<Course[]>([]);
  readonly rooms = signal<Room[]>([]);
  readonly chosen = signal<string[]>([]);
  date = today();
  title = '';
  allPoints: number | null = null;
  allPenalty: number | null = null;
  questions: Draft[] = [this.blank(), this.blank()];

  total(): string { return num(this.questions.reduce((sum, q) => sum + (Number(q.puntos) || 0), 0)); }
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
