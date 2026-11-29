import { Component, input } from '@angular/core';
import { STATUS_COLOR, STATUS_LABEL } from '../core/format';

@Component({
  selector: 'app-status',
  template: `<span class="tag" [class]="'tag ' + (colors[value()] ?? '')">{{ labels[value()] ?? value() }}</span>`,
})
export class Status {
  readonly value = input.required<string>();
  readonly labels = STATUS_LABEL;
  readonly colors = STATUS_COLOR;
}
