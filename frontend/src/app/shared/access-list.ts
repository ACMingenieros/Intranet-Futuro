import { Component, inject } from '@angular/core';
import { Ui } from '../core/ui';
import { Modal } from './modal';

/** Muestra una sola vez los accesos al portal recién generados, para entregarlos a cada alumno. */
@Component({
  selector: 'app-access-list',
  imports: [Modal],
  template: `
    <app-modal title="Acceso al portal del estudiante" [wide]="ui.accesses().length > 1" (closed)="close()">
      <p>Entrega estos datos a {{ ui.accesses().length > 1 ? 'cada estudiante' : 'el estudiante' }}. Entra en esta misma dirección; al ingresar deberá cambiar la contraseña.</p>
      <p class="hint">Anótalos o descárgalos ahora: la contraseña temporal no se vuelve a mostrar. Si se pierde, genera una nueva desde la ficha del estudiante.</p>
      <div class="table-wrap"><table>
        <thead><tr><th>Estudiante</th><th>Usuario</th><th>Contraseña temporal</th></tr></thead>
        <tbody>@for (a of ui.accesses(); track a.alumnoId) { <tr><td>{{ a.alumno }}</td><td class="mono">{{ a.usuario }}</td><td class="mono">{{ a.clave }}</td></tr> }</tbody>
      </table></div>
      <div class="form-actions"><button type="button" class="btn" (click)="download()">Descargar (Excel)</button><button type="button" class="btn btn-primary" (click)="close()">Listo, ya los anoté</button></div>
    </app-modal>
  `,
})
export class AccessList {
  readonly ui = inject(Ui);

  close(): void { this.ui.accesses.set([]); }
  /** CSV con punto y coma: Excel en español lo abre en columnas. */
  download(): void {
    const cell = (v: string) => '"' + v.replace(/"/g, '""') + '"';
    const rows = [['Estudiante', 'Usuario', 'Contraseña temporal'], ...this.ui.accesses().map(a => [a.alumno, a.usuario, a.clave])];
    const blob = new Blob(['﻿' + rows.map(r => r.map(cell).join(';')).join('\r\n')], { type: 'text/csv;charset=utf-8' });
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = 'accesos-portal.csv';
    link.click();
    setTimeout(() => URL.revokeObjectURL(url), 2000);
  }
}
