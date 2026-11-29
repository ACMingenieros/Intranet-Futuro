import { Component, input, output } from '@angular/core';
import { DialogModule } from 'primeng/dialog';

@Component({
  selector: 'app-modal',
  imports: [DialogModule],
  template: `
    <p-dialog [visible]="true" (visibleChange)="onVisible($event)" [header]="title()" [modal]="true" [draggable]="false"
      [resizable]="false" appendTo="body" styleClass="futuro-dialog" [style]="{ width: wide() ? 'min(60rem, 96vw)' : 'min(36rem, 96vw)' }">
      <ng-content />
    </p-dialog>
  `,
})
export class Modal {
  readonly title = input.required<string>();
  readonly wide = input(false);
  readonly closed = output<void>();
  onVisible(visible: boolean): void { if (!visible) this.closed.emit(); }
}
