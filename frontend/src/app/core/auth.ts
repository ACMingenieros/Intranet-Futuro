import { HttpClient, HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject, Injectable, signal } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { catchError, firstValueFrom, from, switchMap, throwError } from 'rxjs';
import { Me, Permission } from './models';

interface Access { accessToken: string; expiresIn: number; }

/** Sesión: el token de acceso vive solo en memoria; la renovación va en una cookie que la página no puede leer. */
@Injectable({ providedIn: 'root' })
export class Auth {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  token: string | null = null;
  readonly me = signal<Me | null>(null);
  readonly ready = signal(false);
  readonly offline = signal(false);
  private renewing?: Promise<boolean>;
  private reloading?: Promise<void>;

  async init(): Promise<void> {
    this.offline.set(false);
    try {
      if (await this.refresh()) await this.loadMe();
      this.ready.set(true);
    } catch {
      this.offline.set(true);
    }
  }

  async login(login: string, clave: string): Promise<void> {
    const access = await firstValueFrom(this.http.post<Access>('/api/auth/login', { login, clave }));
    this.token = access.accessToken;
    await this.router.navigateByUrl('/');
    await this.loadMe();
  }

  /** false = no hay sesión. Lanza el error si el servidor no responde. */
  refresh(): Promise<boolean> {
    this.renewing ??= this.doRefresh().finally(() => (this.renewing = undefined));
    return this.renewing;
  }
  private async doRefresh(): Promise<boolean> {
    try {
      const access = await firstValueFrom(this.http.post<Access>('/api/auth/refresh', {}));
      this.token = access.accessToken;
      return true;
    } catch (error) {
      if (error instanceof HttpErrorResponse && (error.status === 401 || error.status === 403)) return false;
      throw error;
    }
  }

  loadMe(): Promise<void> {
    this.reloading ??= firstValueFrom(this.http.get<Me>('/api/auth/me'))
      .then(me => this.me.set(me))
      .finally(() => (this.reloading = undefined));
    return this.reloading;
  }

  async logout(): Promise<void> {
    try {
      await firstValueFrom(this.http.post('/api/auth/logout', {}));
    } finally {
      this.expired();
    }
  }

  expired(): void {
    this.token = null;
    this.me.set(null);
  }

  can(permission: Permission): boolean {
    return this.me()?.permisos.includes(permission) ?? false;
  }
}

const SESSION_URL = /\/api\/auth\/(login|refresh|logout)$/;

export const authInterceptor: HttpInterceptorFn = (request, next) => {
  const auth = inject(Auth);
  if (SESSION_URL.test(request.url)) return next(request);
  const send = () => next(auth.token ? request.clone({ setHeaders: { Authorization: `Bearer ${auth.token}` } }) : request);
  return send().pipe(catchError((error: HttpErrorResponse) => {
    // Un 403 puede significar que los permisos cambiaron (por ejemplo, se abrió el panel en otra pestaña).
    if (error.status === 403 && !request.url.endsWith('/api/auth/me')) void auth.loadMe().catch(() => {});
    if (error.status !== 401) return throwError(() => error);
    return from(auth.refresh()).pipe(switchMap(renewed => {
      if (renewed) return send();
      auth.expired();
      return throwError(() => error);
    }));
  }));
};

export function needs(permission: Permission): CanActivateFn {
  return () => inject(Auth).can(permission) || inject(Router).parseUrl('/');
}
