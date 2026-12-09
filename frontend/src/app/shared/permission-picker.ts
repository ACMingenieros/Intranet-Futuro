import { Component, computed, input, model } from '@angular/core';
import { Permission, PermissionInfo } from '../core/models';

/** Casillas del catálogo de permisos, agrupadas. `locked` = ya incluidos (por ejemplo, por el rol): se ven marcados y no se tocan. */
@Component({
  selector: 'app-permission-picker',
  template: `
    @for (g of groups(); track g.name) {
      <fieldset class="permission-group"><legend>{{ g.name }}</legend>
        @for (p of g.items; track p.codigo) {
          <label class="check" [class.muted]="locked().includes(p.codigo)">
            <input type="checkbox" [checked]="value().includes(p.codigo) || locked().includes(p.codigo)" [disabled]="disabled() || locked().includes(p.codigo)" (change)="toggle(p.codigo)" />
            {{ p.descripcion }}@if (locked().includes(p.codigo)) { <small> (ya lo da el rol)</small> }
          </label>
        }
      </fieldset>
    }
  `,
})
export class PermissionPicker {
  readonly catalog = input.required<PermissionInfo[]>();
  readonly locked = input<Permission[]>([]);
  readonly disabled = input(false);
  readonly value = model<Permission[]>([]);
  readonly groups = computed(() => {
    const out: { name: string; items: PermissionInfo[] }[] = [];
    for (const p of this.catalog()) {
      const last = out[out.length - 1];
      if (last?.name === p.grupo) last.items.push(p); else out.push({ name: p.grupo, items: [p] });
    }
    return out;
  });

  toggle(code: Permission): void {
    const current = this.value();
    this.value.set(current.includes(code) ? current.filter(c => c !== code) : [...current, code]);
  }
}
