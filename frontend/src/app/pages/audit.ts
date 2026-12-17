import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Api, errorText } from '../core/api';
import { fechaHora, ROLE_LABEL } from '../core/format';
import { AuditPage as Page, AuditRow } from '../core/models';
import { Ui } from '../core/ui';
import { Modal } from '../shared/modal';

function pretty(json: string | null): string {
  if (!json) return '—';
  try { return JSON.stringify(JSON.parse(json), null, 2); } catch { return json; }
}

@Component({
  selector: 'app-audit',
  imports: [FormsModule, Modal],
  template: `
    <div class="page-title"><div><h1>Registro de actividad</h1><p>Quién hizo qué y cuándo. Desde el sistema no se puede editar ni borrar.</p></div>
      <div class="title-actions"><button type="button" class="btn" (click)="export()">Exportar todo el registro</button></div>
    </div>
    <form class="filter-bar attendance-filters audit-filters" (ngSubmit)="load(0)">
      <label class="field grow">Buscar<input type="search" name="texto" [(ngModel)]="filter.texto" placeholder="Alumno, matadero…" /></label>
      <button type="button" class="btn attendance-filter-toggle" aria-controls="audit-filter-options" [attr.aria-expanded]="filtersOpen()" (click)="filtersOpen.set(!filtersOpen())"><span>Filtros</span><svg class="attendance-filter-chevron" [class.open]="filtersOpen()" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="m6 9 6 6 6-6"/></svg></button>
      <div id="audit-filter-options" class="attendance-filter-options" [class.open]="filtersOpen()">
        <label class="field">Desde<input type="date" name="desde" [(ngModel)]="filter.desde" (change)="load(0)" /></label>
        <label class="field">Hasta<input type="date" name="hasta" [min]="filter.desde" [(ngModel)]="filter.hasta" (change)="load(0)" /></label>
        <label class="field">Usuario<select name="usuario" [(ngModel)]="filter.usuario" (change)="load(0)"><option value="">Todos</option>@for (u of data()?.usuarios; track u) { <option [value]="u">{{ u }}</option> }</select></label>
        <label class="field">Acción<select name="accion" [(ngModel)]="filter.accion" (change)="load(0)"><option value="">Todas</option>@for (a of data()?.acciones; track a) { <option [value]="a">{{ a }}</option> }</select></label>
        <label class="field">Sobre<select name="entidad" [(ngModel)]="filter.entidad" (change)="load(0)"><option value="">Todo</option>@for (e of data()?.entidades; track e) { <option [value]="e">{{ e }}</option> }</select></label>
        <button type="button" class="btn attendance-reset" aria-label="Restablecer filtros" title="Restablecer filtros" (click)="clear()"><svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M3 4v6h6M3.5 10a8.5 8.5 0 1 1 1 8"/></svg></button>
        <button type="submit" class="btn btn-primary audit-submit">Buscar</button>
      </div>
    </form>
    <div class="quick-filters"><button type="button" class="chip" (click)="only('respuestas')">Cambios en notas de mataderos</button><button type="button" class="chip" (click)="only('asistencia')">Correcciones de asistencia</button></div>
    @if (error()) { <p class="form-error" role="alert">{{ error() }}</p> }
    @if (data(); as d) {
      <section class="surface"><div class="table-wrap"><table>
        <thead><tr><th>Fecha y hora</th><th>Usuario</th><th>Acción</th><th>Sobre</th><th>Descripción</th><th></th></tr></thead>
        <tbody>
          @for (r of d.filas; track r.id) {
            <tr><td class="nowrap">{{ dateTime(r.fecha) }}</td><td>{{ r.usuario }}<small class="block">{{ r.rol ? roles[r.rol] ?? r.rol : '' }}</small></td><td><span class="tag">{{ r.accion }}</span></td><td>{{ r.entidad }}</td><td class="wrap">{{ r.descripcion }}</td>
              <td class="row-actions"><button type="button" class="btn" (click)="detail.set(r)">Ver detalle</button></td></tr>
          } @empty { <tr><td colspan="6" class="empty">Sin movimientos con esos filtros.</td></tr> }
        </tbody>
      </table></div></section>
      <div class="pager"><button type="button" class="btn" [disabled]="d.pagina === 0" (click)="load(d.pagina - 1)">Anterior</button><span>Página {{ d.pagina + 1 }} de {{ pages(d) }} · {{ d.total }} registro(s)</span><button type="button" class="btn" [disabled]="d.pagina + 1 >= pages(d)" (click)="load(d.pagina + 1)">Siguiente</button></div>
    }
    @if (detail(); as r) {
      <app-modal title="Detalle del cambio" [wide]="true" (closed)="detail.set(null)">
        <p><b>{{ r.usuario }}</b> · {{ dateTime(r.fecha) }} · {{ r.accion }} · IP {{ r.ip ?? '—' }}</p>
        <p>{{ r.descripcion }}</p>
        <div class="two-columns"><div><h3>Antes</h3><pre class="json">{{ format(r.antes) }}</pre></div><div><h3>Después</h3><pre class="json">{{ format(r.despues) }}</pre></div></div>
      </app-modal>
    }
  `,
})
export class AuditPage {
  private readonly api = inject(Api);
  private readonly ui = inject(Ui);
  readonly roles = ROLE_LABEL;
  readonly dateTime = fechaHora;
  readonly format = pretty;
  readonly data = signal<Page | null>(null);
  readonly detail = signal<AuditRow | null>(null);
  readonly error = signal('');
  readonly filtersOpen = signal(false);
  filter = this.blank();
  private request = 0;

  constructor() { void this.load(0); }
  private blank() { return { desde: '', hasta: '', usuario: '', accion: '', entidad: '', texto: '' }; }
  pages(d: Page): number { return Math.max(1, Math.ceil(d.total / d.porPagina)); }
  only(entidad: string): void { this.filter = { ...this.blank(), entidad }; void this.load(0); }
  clear(): void { this.filter = this.blank(); this.filtersOpen.set(false); void this.load(0); }
  async load(pagina: number): Promise<void> {
    const request = ++this.request;
    try {
      const data = await this.api.get<Page>('/bitacora', { ...this.filter, pagina });
      if (request === this.request) { this.data.set(data); this.error.set(''); }
    } catch (e) { if (request === this.request) this.error.set(errorText(e)); }
  }
  export(): void { void this.ui.run(() => this.api.download('/exportar/bitacora'), 'Archivo descargado'); }
}
