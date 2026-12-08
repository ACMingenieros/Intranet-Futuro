import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { ApplicationConfig, inject, provideAppInitializer, provideBrowserGlobalErrorListeners } from '@angular/core';
import { provideRouter, withComponentInputBinding, withHashLocation } from '@angular/router';
import { routes } from './app.routes';
import { Auth, authInterceptor } from './core/auth';

export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    provideHttpClient(withInterceptors([authInterceptor])),
    // La sesión se recupera antes de la primera navegación: si no, al recargar los permisos aún no existen.
    provideAppInitializer(() => inject(Auth).init()),
    provideRouter(routes, withHashLocation(), withComponentInputBinding())
  ]
};
