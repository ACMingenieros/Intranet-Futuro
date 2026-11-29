import { HttpClient, HttpErrorResponse, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { firstValueFrom } from 'rxjs';

export type Params = Record<string, string | number | boolean | null | undefined>;

/** Mensaje legible de un error de la API. */
export function errorText(error: unknown): string {
  if (error instanceof HttpErrorResponse) {
    if (error.status === 0) return 'No hay conexión con el servidor. Revisa que el sistema esté encendido.';
    const message = (error.error as { mensaje?: string } | null)?.mensaje;
    if (message) return message;
    if (error.status === 403) return 'Tu usuario no tiene permiso para esta acción.';
    if (error.status === 401) return 'La sesión terminó. Vuelve a ingresar.';
    return `El servidor respondió con un error (${error.status}).`;
  }
  return error instanceof Error ? error.message : 'Ocurrió un error inesperado.';
}

function query(params: Params = {}): HttpParams {
  let out = new HttpParams();
  for (const [key, value] of Object.entries(params)) {
    if (value !== null && value !== undefined && value !== '') out = out.set(key, String(value));
  }
  return out;
}

@Injectable({ providedIn: 'root' })
export class Api {
  private readonly http = inject(HttpClient);

  get<T>(path: string, params?: Params): Promise<T> {
    return firstValueFrom(this.http.get<T>('/api' + path, { params: query(params) }));
  }
  post<T = void>(path: string, body: unknown = {}): Promise<T> {
    return firstValueFrom(this.http.post<T>('/api' + path, body));
  }
  put<T = void>(path: string, body: unknown): Promise<T> {
    return firstValueFrom(this.http.put<T>('/api' + path, body));
  }
  delete(path: string): Promise<void> {
    return firstValueFrom(this.http.delete<void>('/api' + path));
  }
  /** Sube un archivo como campo multipart. */
  async upload(path: string, field: string, file: File): Promise<void> {
    const form = new FormData();
    form.append(field, file);
    await firstValueFrom(this.http.post<void>('/api' + path, form));
  }
  /** Imagen protegida por sesión: se pide con el token y se muestra con una URL local. Null si no hay imagen. */
  async imageUrl(path: string): Promise<string | null> {
    try {
      const blob = await firstValueFrom(this.http.get('/api' + path, { responseType: 'blob' }));
      return URL.createObjectURL(blob);
    } catch {
      return null;
    }
  }
  /** Convierte un Excel o CSV en filas. */
  async readTable(file: File): Promise<string[][]> {
    const form = new FormData();
    form.append('archivo', file);
    return (await this.post<{ filas: string[][] }>('/importar/leer', form)).filas;
  }
  async download(path: string, params?: Params): Promise<void> {
    try {
      const response = await firstValueFrom(this.http.get('/api' + path,
        { params: query(params), responseType: 'blob', observe: 'response' }));
      const name = /filename="?([^";]+)"?/.exec(response.headers.get('Content-Disposition') ?? '')?.[1] ?? 'datos.xlsx';
      const url = URL.createObjectURL(response.body!);
      const link = document.createElement('a');
      link.href = url;
      link.download = name;
      link.click();
      setTimeout(() => URL.revokeObjectURL(url), 2000);
    } catch (error) {
      // En descargas el cuerpo del error llega como archivo.
      if (error instanceof HttpErrorResponse && error.error instanceof Blob) {
        const body = await error.error.text();
        try {
          throw new Error((JSON.parse(body) as { mensaje: string }).mensaje);
        } catch (inner) {
          if (inner instanceof SyntaxError) throw new Error(`No se pudo descargar (${error.status}).`);
          throw inner;
        }
      }
      throw error;
    }
  }
}
