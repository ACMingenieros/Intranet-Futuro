import { AfterViewInit, Component, ElementRef, input, output, viewChild } from '@angular/core';

/** Ventana modal con el <dialog> nativo del navegador: Esc o la X la cierran; el fondo queda bloqueado. */
@Component({
  selector: 'app-modal',
  template: `
    <dialog #dialog class="modal" [class.wide]="wide()" [class.alert-modal]="alert()" [attr.aria-label]="title()" (cancel)="$event.preventDefault(); closed.emit()">
      <header class="modal-head"><h2>{{ title() }}</h2><button type="button" class="modal-close" aria-label="Cerrar" (click)="closed.emit()">×</button></header>
      <div class="modal-body"><ng-content /></div>
    </dialog>
  `,
})
export class Modal implements AfterViewInit {
  readonly title = input.required<string>();
  readonly wide = input(false);
  readonly alert = input(false);
  readonly closed = output<void>();
  private readonly dialog = viewChild.required<ElementRef<HTMLDialogElement>>('dialog');

  ngAfterViewInit(): void { this.dialog().nativeElement.showModal(); }
}
