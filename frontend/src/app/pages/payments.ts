import { Component, computed, effect, inject, input, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { Api, errorText } from '../core/api';
import { Auth } from '../core/auth';
import { fecha, fechaHora, matches, money, PAYMENT_METHODS, today } from '../core/format';
import { Charge, Debtor, Notices, PaymentSettings, Receipt } from '../core/models';
import { Ui } from '../core/ui';
import { Modal } from '../shared/modal';
import { Status } from '../shared/status';
import { StudentPicker } from '../shared/student-picker';

type View = 'deudores' | 'cuotas' | 'ajustes';
const PAGE = 10;

@Component({
  selector: 'app-payments',
  imports: [FormsModule, RouterLink, Modal, Status, StudentPicker],
  template: `
    <div class="page-title"><div><h1>Pagos</h1><p>Mensualidades, cobros y deudas.</p></div>
      <div class="title-actions"><button type="button" class="btn" (click)="export()">Exportar</button>@if (manage()) { <button type="button" class="btn btn-primary" (click)="openNew()">Nuevo cargo</button> }</div>
    </div>
    <div class="tabs" role="tablist" aria-label="Secciones de pagos">
      <button type="button" role="tab" [attr.aria-selected]="view() === 'deudores'" (click)="setView('deudores')">Deudores</button>
      <button type="button" role="tab" [attr.aria-selected]="view() === 'cuotas'" (click)="setView('cuotas')">Cuotas y cobros</button>
      <button type="button" role="tab" [attr.aria-selected]="view() === 'ajustes'" (click)="setView('ajustes')">Configuración</button>
    </div>
    @if (settings() && !settings()!.mensualidad && view() !== 'ajustes') { <p class="info-strip">Mensualidad sin configurar: no se generan cuotas (salvo alumnos con monto propio). <button type="button" class="btn btn-link" (click)="setView('ajustes')">Configurarla</button></p> }
    @if (view() !== 'ajustes') {
      <div class="filter-bar attendance-filters payment-filters">
        <label class="field grow">Buscar<input type="search" name="q" [ngModel]="query()" (ngModelChange)="query.set($event); resetPages()" placeholder="Nombre o DNI" /></label>
        <button type="button" class="btn attendance-filter-toggle" aria-controls="payment-filter-options" [attr.aria-expanded]="filtersOpen()" (click)="filtersOpen.set(!filtersOpen())"><span>Filtros</span><svg class="attendance-filter-chevron" [class.open]="filtersOpen()" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="m6 9 6 6 6-6"/></svg></button>
        <div id="payment-filter-options" class="attendance-filter-options" [class.open]="filtersOpen()">
        <label class="field">Aula<select name="aula" [ngModel]="room()" (ngModelChange)="room.set($event); resetPages()"><option value="">Todas</option>@for (r of rooms(); track r) { <option [value]="r">{{ r }}</option> }</select></label>
        @if (view() === 'deudores') {
          <label class="field">Tipo de deuda<select name="tipoDeuda" [ngModel]="debtorType()" (ngModelChange)="debtorType.set($event); debtorPage.set(0)"><option value="vencida">Deuda vencida</option><option value="proxima">Próximos vencimientos</option></select></label>
        }
        @if (view() === 'cuotas') {
          <label class="field">Estado<select name="estado" [ngModel]="state()" (ngModelChange)="state.set($event); resetPages()"><option value="">Todos</option><option value="deuda">Con saldo</option><option value="VENCIDO">Vencido</option><option value="PARCIAL">Parcial</option><option value="PENDIENTE">Pendiente</option><option value="PAGADO">Pagado</option><option value="ANULADO">Anulado</option></select></label>
          <label class="field">Mes de vencimiento<input type="month" name="mes" [ngModel]="month()" (ngModelChange)="month.set($event); resetPages()" /></label>
        }
        <button type="button" class="btn attendance-reset" aria-label="Restablecer filtros" title="Restablecer filtros" (click)="resetFilters()"><svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M3 4v6h6M3.5 10a8.5 8.5 0 1 1 1 8"/></svg></button>
        </div>
        @if (student()) { <button type="button" class="chip" (click)="student.set(''); resetPages()">{{ studentName() }} <b aria-hidden="true">×</b></button> }
      </div>
    }
    <div class="payments-content">
    @switch (view()) {
      @case ('deudores') {
        @if (currentDebtorBlock(); as block) {
          <section class="surface debtor-panel"><div class="section-heading"><div><h2>{{ block.title }} <span class="debtor-count">{{ block.rows.length }}</span></h2><p>Total {{ cash(block.total) }}</p></div></div>
            <div class="table-wrap"><table>
              <thead><tr><th>Alumno</th><th>Aula</th><th>{{ block.dateTitle }}</th><th>Saldo</th><th></th></tr></thead>
              <tbody>
                @for (d of debtorRows(); track d.alumnoId) { <tr class="clickable-row" role="link" tabindex="0" [attr.aria-label]="'Ver pagos de ' + d.apellidos + ', ' + d.nombres + ', DNI ' + d.dni" (click)="openStudent($event, d.alumnoId)" (keydown.enter)="openStudent($event, d.alumnoId)"><td><a [routerLink]="['/alumnos', d.alumnoId]" (click)="$event.stopPropagation()">{{ d.apellidos }}, {{ d.nombres }}</a><small class="block">{{ d.dni }}</small></td><td>{{ d.aula }}</td><td>{{ date(d.vence) }}</td><td class="nowrap" [class.down]="block.overdue">{{ cash(d.saldo) }}</td><td class="row-actions"><button type="button" class="btn" (click)="$event.stopPropagation(); showStudent(d.alumnoId)">{{ manage() ? 'Cobrar' : 'Ver cuotas' }}</button></td></tr> }
                @empty { <tr><td colspan="5" class="empty">{{ block.empty }}</td></tr> }
              </tbody>
            </table></div>
            @if (block.rows.length > page) { <div class="pager"><button type="button" class="btn" [disabled]="debtorPage() === 0" (click)="debtorPage.update(p => p - 1)">Anterior</button><span>Página {{ debtorPage() + 1 }} de {{ pages(block.rows.length) }} · {{ rangeStart(debtorPage(), block.rows.length) }}–{{ rangeEnd(debtorPage(), block.rows.length) }} de {{ block.rows.length }}</span><button type="button" class="btn" [disabled]="debtorPage() + 1 >= pages(block.rows.length)" (click)="debtorPage.update(p => p + 1)">Siguiente</button></div> }
          </section>
        }
      }
      @case ('cuotas') {
        <p class="summary-line"><b>{{ filtered().length }} cuota(s)</b><span>Saldo pendiente: {{ cash(sum('saldo')) }}</span><span>Cobrado: {{ cash(sum('pagado')) }}</span></p>
        <section class="surface"><div class="table-wrap"><table class="compact">
          <thead><tr><th>Alumno</th><th>Concepto</th><th>Vence</th><th>Monto</th><th>Pagado</th><th>Saldo</th><th>Estado</th><th></th></tr></thead>
          <tbody>
            @for (c of chargeRows(); track c.id) {
              <tr class="clickable-row" [class.muted]="c.estado === 'ANULADO'" role="link" tabindex="0" [attr.aria-label]="'Ver perfil de ' + c.apellidos + ', ' + c.nombres" (click)="openStudent($event, c.alumnoId)" (keydown.enter)="openStudent($event, c.alumnoId)"><td><a [routerLink]="['/alumnos', c.alumnoId]" (click)="$event.stopPropagation()">{{ c.apellidos }}, {{ c.nombres }}</a><small class="block">{{ c.aula }}</small></td><td>{{ c.concepto }}@if (c.motivoAnulacion) { <small class="block">{{ c.motivoAnulacion }}</small> }</td><td>{{ date(c.vence) }}</td><td>{{ cash(c.monto) }}</td><td>{{ cash(c.pagado) }}</td><td>{{ cash(c.estado === 'ANULADO' ? 0 : c.saldo) }}</td><td><app-status [value]="c.estado" /></td>
                <td class="row-actions">
                  @if (manage() && c.estado !== 'ANULADO' && c.saldo > 0) { <button type="button" class="btn btn-primary" (click)="$event.stopPropagation(); openPay(c)">Cobrar</button> }
                  @if (c.pagado > 0 || manage()) { <button type="button" class="btn" (click)="$event.stopPropagation(); openHistory(c)">Pagos</button> }
                  @if (c.estado !== 'ANULADO') { @if (manage()) { <button type="button" class="btn" (click)="$event.stopPropagation(); openEdit(c)">Editar</button> } @if (canVoid()) { <button type="button" class="btn" (click)="$event.stopPropagation(); void_(c, true)">Anular</button> } } @else if (canVoid()) { <button type="button" class="btn" (click)="$event.stopPropagation(); void_(c, false)">Restaurar</button> }
                </td></tr>
            } @empty { <tr><td colspan="8" class="empty">{{ loading() ? 'Cargando…' : 'No hay cuotas con esos filtros.' }}</td></tr> }
          </tbody>
        </table></div>
        @if (filtered().length > page) { <div class="pager payments-pager"><button type="button" class="btn" [disabled]="chargePage() === 0" (click)="chargePage.update(p => p - 1)">Anterior</button><span>Página {{ chargePage() + 1 }} de {{ pages(filtered().length) }} · {{ rangeStart(chargePage(), filtered().length) }}–{{ rangeEnd(chargePage(), filtered().length) }} de {{ filtered().length }}</span><button type="button" class="btn" [disabled]="chargePage() + 1 >= pages(filtered().length)" (click)="chargePage.update(p => p + 1)">Siguiente</button></div> }
        </section>
      }
      @case ('ajustes') {
        <section class="surface padded payment-settings">
          <form class="form" (ngSubmit)="saveSettings()">
            <div class="payment-settings-heading"><div><h2>Reglas de mensualidad</h2><p>Valores por defecto para alumnos que no tienen una configuración propia.</p></div></div>
            <div class="payment-setting-grid">
              <label class="field">Mensualidad general (S/)<input type="number" name="mensualidad" [(ngModel)]="form.mensualidad" min="0" step="0.01" [disabled]="!canConfigure()" /><small>Monto mensual base por alumno.</small></label>
              <label class="field">Día de pago<input type="number" name="diaPago" [(ngModel)]="form.diaPago" min="1" max="31" [disabled]="!canConfigure()" /><small>Día del mes en que vence la cuota.</small></label>
              <label class="field">Aviso de vencimiento<input type="number" name="diasAviso" [(ngModel)]="form.diasAviso" min="0" max="60" [disabled]="!canConfigure()" /><small>Días previos para mostrar próximos vencimientos.</small></label>
            </div>
            <aside class="payment-settings-note"><b>Ten en cuenta</b><p>Cada alumno puede tener monto y día propios en su ficha. Cambiar estas reglas no modifica cuotas ya creadas. En meses cortos, el día 31 se ajusta al último día del mes.</p></aside>
            @if (formError()) { <p class="form-error" role="alert">{{ formError() }}</p> }
            @if (canConfigure()) { <div class="form-actions"><button type="submit" class="btn btn-primary">Guardar</button></div> }
          </form>
        </section>
      }
    }
    </div>
    @if (paying(); as c) {
      <app-modal title="Registrar pago" (closed)="paying.set(null)">
        <form class="form" (ngSubmit)="pay(c)">
          <p><b>{{ c.apellidos }}, {{ c.nombres }}</b> · {{ c.concepto }} · saldo {{ cash(c.saldo) }}</p>
          <div class="form-row"><label class="field">Monto (S/)<input type="number" name="monto" [(ngModel)]="payment.monto" min="0.01" step="0.01" required /></label><label class="field">Fecha<input type="date" name="fecha" [(ngModel)]="payment.fecha" [max]="maxDate" required /></label></div>
          <div class="form-row"><label class="field">Medio<select name="medio" [(ngModel)]="payment.medio">@for (m of methods; track m) { <option [value]="m">{{ m }}</option> }</select></label><label class="field">N° de operación o recibo<input name="referencia" [(ngModel)]="payment.referencia" maxlength="80" /></label></div>
          @if (formError()) { <p class="form-error" role="alert">{{ formError() }}</p> }
          <div class="form-actions"><button type="button" class="btn" (click)="paying.set(null)">Cancelar</button><button type="submit" class="btn btn-primary" [disabled]="busy()">Registrar pago</button></div>
        </form>
      </app-modal>
    }
    @if (history(); as c) {
      <app-modal title="Pagos de la cuota" [wide]="true" (closed)="history.set(null)">
        <p><b>{{ c.apellidos }}, {{ c.nombres }}</b> · {{ c.concepto }}</p>
        <div class="table-wrap"><table>
          <thead><tr><th>Fecha</th><th>Monto</th><th>Medio</th><th>Registrado por</th><th>Estado</th><th></th></tr></thead>
          <tbody>
            @for (p of receiptRows(); track p.id) {
              <tr [class.muted]="p.anuladoEn"><td>{{ date(p.fecha) }}</td><td>{{ cash(p.monto) }}</td><td>{{ p.medio }}<small class="block">{{ p.referencia }}</small></td><td>{{ p.registradoPor }}<small class="block">{{ dateTime(p.creadoEn) }}</small></td>
                <td>@if (p.anuladoEn) { Anulado por {{ p.anuladoPor }}<small class="block">{{ p.motivoAnulacion }}</small> } @else { Válido }</td>
                <td class="row-actions">@if (canVoid() && !p.anuladoEn) { <button type="button" class="btn" (click)="voidReceipt(p, c)">Anular</button> }</td></tr>
            } @empty { <tr><td colspan="6" class="empty">Sin pagos registrados.</td></tr> }
          </tbody>
        </table></div>
        @if (receipts().length > page) { <div class="pager payments-pager"><button type="button" class="btn" [disabled]="receiptPage() === 0" (click)="receiptPage.update(p => p - 1)">Anterior</button><span>Página {{ receiptPage() + 1 }} de {{ pages(receipts().length) }} · {{ rangeStart(receiptPage(), receipts().length) }}–{{ rangeEnd(receiptPage(), receipts().length) }} de {{ receipts().length }}</span><button type="button" class="btn" [disabled]="receiptPage() + 1 >= pages(receipts().length)" (click)="receiptPage.update(p => p + 1)">Siguiente</button></div> }
      </app-modal>
    }
    @if (editing(); as c) {
      <app-modal title="Editar cuota" (closed)="editing.set(null)">
        <form class="form" (ngSubmit)="saveEdit(c)">
          <p><b>{{ c.apellidos }}, {{ c.nombres }}</b></p>
          <label class="field">Concepto<input name="concepto" [(ngModel)]="charge.concepto" maxlength="120" required /></label>
          <div class="form-row"><label class="field">Monto (S/)<input type="number" name="monto" [(ngModel)]="charge.monto" min="0.01" step="0.01" required /></label><label class="field">Vence<input type="date" name="vence" [(ngModel)]="charge.vence" required /></label></div>
          <label class="field">Motivo del cambio<input name="motivo" [(ngModel)]="charge.motivo" maxlength="300" required autocomplete="off" /></label>
          @if (formError()) { <p class="form-error" role="alert">{{ formError() }}</p> }
          <div class="form-actions"><button type="button" class="btn" (click)="editing.set(null)">Cancelar</button><button type="submit" class="btn btn-primary" [disabled]="busy()">Guardar</button></div>
        </form>
      </app-modal>
    }
    @if (creating()) {
      <app-modal title="Nuevo cargo" (closed)="creating.set(false)">
        <form class="form" (ngSubmit)="create()">
          <app-student-picker [(selected)]="selected" />
          <label class="field">Concepto<input name="concepto" [(ngModel)]="charge.concepto" maxlength="120" required placeholder="Ej. Matrícula, material" /></label>
          <div class="form-row"><label class="field">Monto (S/)<input type="number" name="monto" [(ngModel)]="charge.monto" min="0.01" step="0.01" required /></label><label class="field">Vence<input type="date" name="vence" [(ngModel)]="charge.vence" required /></label></div>
          @if (formError()) { <p class="form-error" role="alert">{{ formError() }}</p> }
          <div class="form-actions"><button type="button" class="btn" (click)="creating.set(false)">Cancelar</button><button type="submit" class="btn btn-primary" [disabled]="busy()">Crear</button></div>
        </form>
      </app-modal>
    }
  `,
})
export class PaymentsPage {
  readonly auth = inject(Auth);
  private readonly api = inject(Api);
  private readonly router = inject(Router);
  private readonly ui = inject(Ui);
  /** Parámetros del enlace desde la campana o la ficha. */
  readonly alumno = input<string>();
  readonly vista = input<string>();
  readonly date = fecha;
  readonly dateTime = fechaHora;
  readonly cash = money;
  readonly methods = PAYMENT_METHODS;
  readonly maxDate = today();
  readonly page = PAGE;
  readonly view = signal<View>('deudores');
  readonly charges = signal<Charge[]>([]);
  readonly notices = signal<Notices | null>(null);
  readonly settings = signal<PaymentSettings | null>(null);
  readonly query = signal('');
  readonly room = signal('');
  readonly state = signal('');
  readonly month = signal('');
  readonly debtorType = signal<'vencida' | 'proxima'>('vencida');
  readonly filtersOpen = signal(false);
  readonly student = signal('');
  readonly debtorPage = signal(0);
  readonly chargePage = signal(0);
  readonly receiptPage = signal(0);
  readonly loading = signal(true);
  readonly busy = signal(false);
  readonly formError = signal('');
  readonly paying = signal<Charge | null>(null);
  readonly editing = signal<Charge | null>(null);
  readonly history = signal<Charge | null>(null);
  readonly receipts = signal<Receipt[]>([]);
  readonly creating = signal(false);
  readonly manage = computed(() => this.auth.can('PAGOS_GESTIONAR'));
  readonly canVoid = computed(() => this.auth.can('PAGOS_ANULAR'));
  readonly canConfigure = computed(() => this.auth.can('PAGOS_CONFIGURAR'));
  form: PaymentSettings = { mensualidad: 0, diaPago: 5, diasAviso: 5 };
  payment = { monto: 0, fecha: today(), medio: 'Efectivo', referencia: '' };
  charge = { concepto: '', monto: null as number | null, vence: today(), motivo: '' };
  selected: string[] = [];

  readonly rooms = computed(() => [...new Set(this.charges().map(c => c.aula))].sort());
  readonly studentName = computed(() => {
    const c = this.charges().find(x => x.alumnoId === this.student());
    return c ? `${c.apellidos}, ${c.nombres}` : 'Alumno sin cuotas';
  });
  private matchesFilters = (r: { apellidos: string; nombres: string; dni: string; aula: string; alumnoId: string }) =>
    (!this.room() || r.aula === this.room()) && (!this.student() || r.alumnoId === this.student())
    && matches(`${r.apellidos} ${r.nombres} ${r.dni}`, this.query().trim());
  readonly filtered = computed(() => this.charges().filter(c => this.matchesFilters(c)
    && (!this.state() || (this.state() === 'deuda' ? c.estado !== 'ANULADO' && c.saldo > 0 : c.estado === this.state()))
    && (!this.month() || c.vence.startsWith(this.month()))));
  readonly debtorBlocks = computed(() => {
    const n = this.notices();
    const block = (title: string, list: Debtor[], overdue: boolean, dateTitle: string, empty: string) => {
      const rows = list.filter(this.matchesFilters);
      return { title, rows, overdue, dateTitle, empty, total: rows.reduce((s, d) => s + d.saldo, 0) };
    };
    return [
      block('Deuda vencida', n?.vencidos ?? [], true, 'Debe desde', 'Nadie tiene deuda vencida con esos filtros.'),
      block(`Vencen en los próximos ${n?.diasAviso ?? 0} días`, n?.porVencer ?? [], false, 'Vence', 'Sin vencimientos próximos.'),
    ];
  });
  readonly currentDebtorBlock = computed(() => this.debtorBlocks()[this.debtorType() === 'vencida' ? 0 : 1]);
  readonly debtorRows = computed(() => {
    const rows = this.currentDebtorBlock().rows;
    return rows.slice(this.debtorPage() * this.page, (this.debtorPage() + 1) * this.page);
  });
  readonly chargeRows = computed(() => this.filtered().slice(this.chargePage() * this.page, (this.chargePage() + 1) * this.page));
  readonly receiptRows = computed(() => this.receipts().slice(this.receiptPage() * this.page, (this.receiptPage() + 1) * this.page));

  constructor() {
    effect(() => {
      const student = this.alumno() ?? '', view = this.vista();
      untracked(() => { this.student.set(student); if (view === 'cuotas' || view === 'deudores' || view === 'ajustes') this.view.set(view); });
    });
    void this.load();
  }
  setView(view: View): void { this.view.set(view); this.filtersOpen.set(false); this.resetPages(); }
  resetPages(): void { this.debtorPage.set(0); this.chargePage.set(0); this.receiptPage.set(0); }
  resetFilters(): void { this.query.set(''); this.room.set(''); this.state.set(''); this.month.set(''); this.student.set(''); this.debtorType.set('vencida'); this.resetPages(); }
  pages(total: number): number { return Math.max(1, Math.ceil(total / this.page)); }
  rangeStart(current: number, total: number): number { return total ? current * this.page + 1 : 0; }
  rangeEnd(current: number, total: number): number { return Math.min((current + 1) * this.page, total); }
  openStudent(event: Event, id: string): void {
    if ((event.target as HTMLElement).closest('button, a, input, select')) return;
    void this.router.navigate(['/alumnos', id]);
  }
  sum(key: 'saldo' | 'pagado'): number {
    return this.filtered().filter(c => c.estado !== 'ANULADO').reduce((s, c) => s + c[key], 0);
  }
  async load(): Promise<void> {
    await this.ui.run(async () => {
      // La lista de cargos genera primero las mensualidades pendientes.
      this.charges.set(await this.api.get<Charge[]>('/pagos'));
      const [notices, settings] = await Promise.all([this.api.get<Notices>('/pagos/avisos'), this.api.get<PaymentSettings>('/pagos/ajustes')]);
      this.notices.set(notices);
      this.settings.set(settings);
      this.form = { ...settings };
    });
    this.loading.set(false);
  }
  private async changed(message: string): Promise<void> {
    this.ui.notify(message);
    this.ui.paymentsChanged.update(n => n + 1);
    await this.load();
  }
  showStudent(id: string): void { this.student.set(id); this.query.set(''); this.state.set('deuda'); this.month.set(''); this.setView('cuotas'); }
  export(): void { void this.ui.run(() => this.api.download('/exportar/pagos'), 'Archivo descargado'); }
  openPay(c: Charge): void { this.payment = { monto: c.saldo, fecha: today(), medio: 'Efectivo', referencia: '' }; this.formError.set(''); this.paying.set(c); }
  openEdit(c: Charge): void { this.charge = { concepto: c.concepto, monto: c.monto, vence: c.vence, motivo: '' }; this.formError.set(''); this.editing.set(c); }
  openNew(): void { this.charge = { concepto: '', monto: null, vence: today(), motivo: '' }; this.selected = this.student() ? [this.student()] : []; this.formError.set(''); this.creating.set(true); }
  async openHistory(c: Charge): Promise<void> {
    this.receipts.set([]);
    this.receiptPage.set(0);
    this.history.set(c);
    await this.ui.run(async () => this.receipts.set(await this.api.get<Receipt[]>(`/pagos/cargos/${c.id}/pagos`)));
  }
  private async submit(action: () => Promise<unknown>, done: () => void, message: string): Promise<void> {
    if (this.busy()) return;
    this.busy.set(true);
    this.formError.set('');
    try { await action(); done(); await this.changed(message); }
    catch (e) { this.formError.set(errorText(e)); }
    finally { this.busy.set(false); }
  }
  pay(c: Charge): void { void this.submit(() => this.api.post(`/pagos/cargos/${c.id}/pagos`, this.payment), () => this.paying.set(null), 'Pago registrado'); }
  saveEdit(c: Charge): void {
    if (!this.charge.motivo.trim()) return this.formError.set('Escribe el motivo del cambio.');
    void this.submit(() => this.api.put('/pagos/cargos/' + c.id, { ...this.charge, alumnoId: c.alumnoId }), () => this.editing.set(null), 'Cuota actualizada');
  }
  create(): void {
    if (!this.selected.length) return this.formError.set('Elige el alumno.');
    void this.submit(() => this.api.post('/pagos/cargos', { ...this.charge, alumnoId: this.selected[0] }), () => this.creating.set(false), 'Cargo creado');
  }
  saveSettings(): void { void this.submit(() => this.api.put('/pagos/ajustes', this.form), () => {}, 'Configuración guardada'); }
  async void_(c: Charge, cancel: boolean): Promise<void> {
    const reason = await this.ui.ask(cancel ? 'Anular cuota' : 'Restaurar cuota', `${c.apellidos}, ${c.nombres} · ${c.concepto} · ${money(c.monto)}`,
      { label: cancel ? 'Anular' : 'Restaurar', danger: cancel, reason: 'Motivo' });
    if (reason === null) return;
    if (await this.ui.run(() => this.api.post(`/pagos/cargos/${c.id}/anulacion`, { motivo: reason, anular: cancel }))) await this.changed(cancel ? 'Cuota anulada' : 'Cuota restaurada');
  }
  async voidReceipt(p: Receipt, c: Charge): Promise<void> {
    this.history.set(null);
    const reason = await this.ui.ask('Anular pago', `${money(p.monto)} del ${fecha(p.fecha)} · ${c.apellidos}, ${c.nombres}`, { label: 'Anular pago', danger: true, reason: 'Motivo' });
    if (reason === null) return;
    if (await this.ui.run(() => this.api.post(`/pagos/recibos/${p.id}/anulacion`, { motivo: reason }))) await this.changed('Pago anulado');
  }
}
