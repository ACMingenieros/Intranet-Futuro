import { CommonModule } from '@angular/common';
import { Component, OnInit } from '@angular/core';
import { FormsModule } from '@angular/forms';

interface TokenResponse { accessToken: string; }
interface Clase {
  id: string;
  grupoId: string;
  inicio: string;
  fin: string;
  metodo: 'LISTA' | 'QR';
  estado: 'PENDIENTE' | 'CERRADA';
}
interface ListaItem {
  matriculaId: string;
  estudianteId: string;
  nombres: string;
  apellidos: string;
  estado: 'PENDIENTE' | 'PRESENTE' | 'TARDE' | 'FALTA';
}

@Component({
  selector: 'app-root',
  imports: [CommonModule, FormsModule],
  styleUrl: './app.scss',
  templateUrl: './app.html',
})
export class App implements OnInit {
  email = '';
  password = '';
  token = '';
  clases: Clase[] = [];
  claseId = '';
  lista: ListaItem[] = [];
  ausentes = new Set<string>();
  qr = '';
  busy = false;
  confirmando = false;
  mensaje = '';
  error = '';

  get clase(): Clase | undefined { return this.clases.find(c => c.id === this.claseId); }
  get presentes(): number { return this.lista.length - this.ausentes.size; }

  async ngOnInit(): Promise<void> {
    try {
      const data = await this.api<TokenResponse>('/api/auth/refresh', 'POST');
      this.token = data.accessToken;
      await this.cargarClases();
    } catch { this.token = ''; }
  }

  async ingresar(): Promise<void> {
    this.error = ''; this.mensaje = '';
    const email = this.email.trim();
    if (!email || !this.password.trim()) {
      this.error = 'Ingresa tu correo y contraseña para continuar.';
      return;
    }
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) {
      this.error = 'Ingresa un correo electrónico válido.';
      return;
    }
    this.busy = true;
    try {
      const data = await this.api<TokenResponse>('/api/auth/login', 'POST', {
        email, password: this.password,
      });
      this.token = data.accessToken;
      this.password = '';
      await this.cargarClases();
    } catch {
      this.error = 'No se pudo iniciar sesión. Revisa las credenciales e inténtalo de nuevo.';
    } finally { this.busy = false; }
  }

  async salir(): Promise<void> {
    try { await this.api('/api/auth/logout', 'POST'); } catch { /* Cerrar la sesión local igualmente. */ }
    this.token = ''; this.clases = []; this.claseId = ''; this.lista = [];
    this.ausentes.clear(); this.confirmando = false;
  }

  async cargarClases(): Promise<void> {
    this.error = '';
    try {
      this.clases = await this.api<Clase[]>('/api/clases', 'GET');
      if (this.claseId && !this.clases.some(c => c.id === this.claseId)) this.claseId = '';
      if (!this.claseId && this.clases.length) this.claseId = this.clases[0].id;
      await this.cargarLista();
    } catch {
      this.error = 'No se pudieron cargar las clases. Tu cuenta debe tener permiso de docente u operador en una sede.';
    }
  }

  async cargarLista(): Promise<void> {
    this.lista = []; this.ausentes = new Set<string>(); this.confirmando = false;
    this.error = ''; this.mensaje = '';
    if (!this.claseId) return;
    try { this.lista = await this.api<ListaItem[]>(`/api/clases/${this.claseId}/lista`, 'GET'); }
    catch { this.error = 'No se pudo cargar el padrón de la clase.'; }
  }

  marcarAusente(id: string, event: Event): void {
    const checked = (event.target as HTMLInputElement).checked;
    const next = new Set(this.ausentes);
    checked ? next.add(id) : next.delete(id);
    this.ausentes = next;
    this.confirmando = false;
  }

  async confirmarLista(): Promise<void> {
    if (!this.clase || this.clase.metodo !== 'LISTA' || this.clase.estado !== 'PENDIENTE') return;
    this.busy = true; this.error = ''; this.mensaje = '';
    try {
      await this.api(`/api/clases/${this.claseId}/confirmar-lista`, 'POST', { faltas: [...this.ausentes] });
      await this.cargarClases();
      this.mensaje = 'Asistencia confirmada y guardada.';
    } catch { this.error = 'No se pudo confirmar la lista. Actualiza el padrón y vuelve a intentarlo.'; }
    finally { this.busy = false; }
  }

  async escanear(): Promise<void> {
    if (!this.qr.trim() || !this.clase) return;
    this.busy = true; this.error = ''; this.mensaje = '';
    try {
      await this.api(`/api/clases/${this.claseId}/escanear`, 'POST', { token: this.qr.trim() });
      this.qr = '';
      await this.cargarLista();
      this.mensaje = 'Asistencia registrada.';
    } catch { this.error = 'No se pudo registrar el QR. Revisa la credencial, el horario y si ya se registró.'; }
    finally { this.busy = false; }
  }

  async cerrarQr(): Promise<void> {
    if (!this.clase || this.clase.metodo !== 'QR') return;
    this.busy = true; this.error = ''; this.mensaje = '';
    try {
      await this.api(`/api/clases/${this.claseId}/cerrar-qr`, 'POST');
      await this.cargarClases();
      this.mensaje = 'Clase cerrada. Se registraron las faltas pendientes.';
    } catch { this.error = 'No se pudo cerrar la clase. La ventana de escaneo debe haber terminado.'; }
    finally { this.busy = false; }
  }

  private async api<T = unknown>(path: string, method: string, body?: unknown): Promise<T> {
    const options: RequestInit = {
      method,
      credentials: 'include',
      headers: {
        ...(body === undefined ? {} : { 'Content-Type': 'application/json' }),
        ...(this.token && !path.startsWith('/api/auth/') ? { Authorization: `Bearer ${this.token}` } : {}),
      },
      body: body === undefined ? undefined : JSON.stringify(body),
    };
    let response = await fetch(path, options);
    if (response.status === 401 && !path.startsWith('/api/auth/')) {
      try {
        const renewed = await this.api<TokenResponse>('/api/auth/refresh', 'POST');
        this.token = renewed.accessToken;
        options.headers = { ...options.headers, Authorization: `Bearer ${this.token}` };
        response = await fetch(path, options);
      } catch { this.token = ''; }
    }
    if (!response.ok) throw new Error(`HTTP ${response.status}`);
    return response.status === 204 ? undefined as T : response.json() as Promise<T>;
  }
}
