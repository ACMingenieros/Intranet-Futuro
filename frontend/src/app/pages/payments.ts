import { Component, computed, effect, inject, input, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Api, errorText } from '../core/api';
import { Auth } from '../core/auth';
import { fecha, fechaHora, matches, money, PAYMENT_METHODS, today } from '../core/format';
import { Charge, Debtor, Notices, PaymentSettings, Receipt } from '../core/models';
import { Ui } from '../core/ui';
import { Modal } from '../shared/modal';
import { Status } from '../shared/status';
import { StudentPicker } from '../shared/student-picker';

type View = 'deudores' | 'cuotas' | 'ajustes';
const PAGE = 100;

@Component({
  selector: 'app-payments',
  imports: [FormsModule, RouterLink, Modal, Status, StudentPicker],
  template: `
    <div class="page-title"><div><h1>Pagos</h1><p>Mensualidades, cobros y deudas.</p></div>
      <div class="title-actions"><button type="button" class="btn" (click)="export()">Exportar</button>@if (manage()) { <button type="button" class="btn btn-primary" (click)="openNew()">Nuevo cargo</button> }</div>
    </div>
    <div class="tabs" role="tablist">
      <button type="button" role="tab" [attr.aria-selected]="view() === 'deudores'" (click)="view.set('deudores')">Deudores</button>
      <button type="button" role="tab" [attr.aria-selected]="view() === 'cuotas'" (click)="view.set('cuotas')">Cuotas y cobros</button>
      <button type="button" role="tab" [attr.aria-selected]="view() === 'ajustes'" (click)="view.set('ajustes')">Configuración</button>
    </div>
    @if (settings() && !settings()!.mensualidad) { <p class="info-strip">Mensualidad sin configurar: no se generan cuotas (salvo alumnos con monto propio). <button type="button" class="btn btn-link" (click)="view.set('ajustes')">Configurarla</button></p> }
    @if (view() !== 'ajustes') {
      <div class="filter-bar">
        <label class="field">Buscar<input type="search" name="q" [ngModel]="query()" (ngModelChange)="query.set($event); limit.set(page)" placeholder="Nombre o DNI" /></label>
        <label class="field">Aula<select name="aula" [ngModel]="room()" (ngModelChange)="room.set($event)"><option value="">Todas</option>@for (r of rooms(); track r) { <option [value]="r">{{ r }}</option> }</select></label>
        @if (view() === 'cuotas') {
          <label class="field">Estado<select name="estado" [ngModel]="state()" (ngModelChange)="state.set($event)"><option value="">Todos</option><option value="deuda">Con saldo</option><option value="VENCIDO">Vencido</option><option value="PARCIAL">Parcial</option><option value="PENDIENTE">Pendiente</option><option value="PAGADO">Pagado</option><option value="ANULADO">Anulado</option></select></label>
          <label class="field">Mes de vencimiento<input type="month" name="mes" [ngModel]="month()" (ngModelChange)="month.set($event)" /></label>
        }
        @if (student()) { <button type="button" class="chip" (click)="student.set('')">{{ studentName() }} <b aria-hidden="true">×</b></button> }
      </div>
    }
    @switch (view()) {
      @case ('deudores') {
        @for (block of debtorBlocks(); track block.title) {
          <section class="surface"><div class="section-heading"><div><h2>{{ block.title }} ({{ block.rows.length }})</h2><p>Total {{ cash(block.total) }}</p></div></div>
            <div class="table-wrap"><table>
              <thead><tr><th>Alumno</th><th>Aula</th><th>Teléfono</th><th>Cuotas</th><th>{{ block.dateTitle }}</th><th>Saldo</th><th></th></tr></thead>
              <tbody>
                @for (d of block.rows; track d.alumnoId) { <tr><td><a [routerLink]="['/alumnos', d.alumnoId]">{{ d.apellidos }}, {{ d.nombres }}</a><small class="block">{{ d.dni }}</small></td><td>{{ d.aula }}</td><td>{{ d.telefono ?? '—' }}</td><td>{{ d.cuotas }}</td><td>{{ date(d.vence) }}</td><td [class.down]="block.overdue">{{ cash(d.saldo) }}</td><td class="row-actions"><button type="button" class="btn" (click)="showStudent(d.alumnoId)">{{ manage() ? 'Cobrar' : 'Ver cuotas' }}</button></td></tr> }
                @empty { <tr><td colspan="7" class="empty">{{ block.empty }}</td></tr> }
              </tbody>
            </table></div>
          </section>
        }
      }
      @case ('cuotas') {
        <p class="summary-line"><b>{{ filtered().length }} cuota(s)</b><span>Saldo pendiente: {{ cash(sum('saldo')) }}</span><span>Cobrado: {{ cash(sum('pagado')) }}</span></p>
        <section class="surface"><div class="table-wrap"><table class="compact">
          <thead><tr><th>Alumno</th><th>Concepto</th><th>Vence</th><th>Monto</th><th>Pagado</th><th>Saldo</th><th>Estado</th><th></th></tr></thead>
          <tbody>
            @for (c of filtered().slice(0, limit()); track c.id) {
              <tr [class.muted]="c.estado === 'ANULADO'"><td><a [routerLink]="['/alumnos', c.alumnoId]">{{ c.apellidos }}, {{ c.nombres }}</a><small class="block">{{ c.aula }}</small></td><td>{{ c.concepto }}@if (c.motivoAnulacion) { <small class="block">{{ c.motivoAnulacion }}</small> }</td><td>{{ date(c.vence) }}</td><td>{{ cash(c.monto) }}</td><td>{{ cash(c.pagado) }}</td><td>{{ cash(c.estado === 'ANULADO' ? 0 : c.saldo) }}</td><td><app-status [value]="c.estado" /></td>
                <td class="row-actions">
                  @if (manage() && c.estado !== 'ANULADO' && c.saldo > 0) { <button type="button" class="btn btn-primary" (click)="openPay(c)">Cobrar</button> }
                  @if (c.pagado > 0 || manage()) { <button type="button" class="btn" (click)="openHistory(c)">Pagos</button> }
                  @if (c.estado !== 'ANULADO') { @if (manage()) { <button type="button" class="btn" (click)="openEdit(c)">Editar</button> } @if (canVoid()) { <button type="button" class="btn" (click)="void_(c, true)">Anular</button> } } @else if (canVoid()) { <button type="button" class="btn" (click)="void_(c, false)">Restaurar</button> }
                </td></tr>
            } @empty { <tr><td colspan="8" class="empty">{{ loading() ? 'Cargando…' : 'No hay cuotas con esos filtros.' }}</td></tr> }
          </tbody>
        </table></div>
        @if (filtered().length > limit()) { <button type="button" class="btn btn-block" (click)="limit.set(limit() + page)">Mostrar más</button> }
        </section>
      }
      @case ('ajustes') {
        <section class="surface padded narrow-card">
          <form class="form" (ngSubmit)="saveSettings()">
            <label class="field">Mensualidad general (S/)<input type="number" name="mensualidad" [(ngModel)]="form.mensualidad" min="0" step="0.01" [disabled]="!canConfigure()" /></label>
            <label class="field">Día de pago de cada mes<input type="number" name="diaPago" [(ngModel)]="form.diaPago" min="1" max="31" [disabled]="!canConfigure()" /></label>
            <label class="field">Avisar con estos días de anticipación<input type="number" name="diasAviso" [(ngModel)]="form.diasAviso" min="0" max="60" [disabled]="!canConfigure()" /></label>
            <p class="hint">Cada alumno puede tener monto y día propios (en su ficha). Las cuotas se generan desde la fecha en que empieza a cobrarse hasta hoy más los días de aviso. Cambiar estos valores no modifica las cuotas ya creadas. En meses cortos, el día 31 pasa al último día.</p>
            @if (formError()) { <p class="form-error" role="alert">{{ formError() }}</p> }
            @if (canConfigure()) { <div class="form-actions"><button type="submit" class="btn btn-primary">Guardar</button></div> }
          </form>
        </section>
      }
    }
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
            @for (p of receipts(); track p.id) {
              <tr [class.muted]="p.anuladoEn"><td>{{ date(p.fecha) }}</td><td>{{ cash(p.monto) }}</td><td>{{ p.medio }}<small class="block">{{ p.referencia }}</small></td><td>{{ p.registradoPor }}<small class="block">{{ dateTime(p.creadoEn) }}</small></td>
                <td>@if (p.anuladoEn) { Anulado por {{ p.anuladoPor }}<small class="block">{{ p.motivoAnulacion }}</small> } @else { Válido }</td>
                <td class="row-actions">@if (canVoid() && !p.anuladoEn) { <button type="button" class="btn" (click)="voidReceipt(p, c)">Anular</button> }</td></tr>
            } @empty { <tr><td colspan="6" class="empty">Sin pagos registrados.</td></tr> }
          </tbody>
        </table></div>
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
  readonly student = signal('');
  readonly limit = signal(PAGE);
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

  constructor() {
    effect(() => {
      const student = this.alumno() ?? '', view = this.vista();
      untracked(() => { this.student.set(student); if (view === 'cuotas' || view === 'deudores' || view === 'ajustes') this.view.set(view); });
    });
    void this.load();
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
  showStudent(id: string): void { this.student.set(id); this.query.set(''); this.state.set('deuda'); this.month.set(''); this.view.set('cuotas'); }
  export(): void { void this.ui.run(() => this.api.download('/exportar/pagos'), 'Archivo descargado'); }
  openPay(c: Charge): void { this.payment = { monto: c.saldo, fecha: today(), medio: 'Efectivo', referencia: '' }; this.formError.set(''); this.paying.set(c); }
  openEdit(c: Charge): void { this.charge = { concepto: c.concepto, monto: c.monto, vence: c.vence, motivo: '' }; this.formError.set(''); this.editing.set(c); }
  openNew(): void { this.charge = { concepto: '', monto: null, vence: today(), motivo: '' }; this.selected = this.student() ? [this.student()] : []; this.formError.set(''); this.creating.set(true); }
  async openHistory(c: Charge): Promise<void> {
    this.receipts.set([]);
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
