import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { ApplicationConfig, inject, provideAppInitializer, provideBrowserGlobalErrorListeners } from '@angular/core';
import { provideRouter, withComponentInputBinding, withHashLocation } from '@angular/router';
import { providePrimeNG } from 'primeng/config';
import { definePreset } from '@primeuix/themes';
import Aura from '@primeuix/themes/aura';
import { routes } from './app.routes';
import { Auth, authInterceptor } from './core/auth';

const Futuro = definePreset(Aura, {
  semantic: {
    primary: {
      50: '#fdf4f1', 100: '#f9e7df', 200: '#f2cbbb', 300: '#eaa88e',
      400: '#d77a59', 500: '#b94e30', 600: '#a5381d', 700: '#852c19',
      800: '#682717', 900: '#4d2118', 950: '#30150f'
    }
  }
});

export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    provideHttpClient(withInterceptors([authInterceptor])),
    // La sesión se recupera antes de la primera navegación: si no, al recargar los permisos aún no existen.
    provideAppInitializer(() => inject(Auth).init()),
    provideRouter(routes, withHashLocation(), withComponentInputBinding()),
    providePrimeNG({ theme: { preset: Futuro, options: { darkModeSelector: false } } })
  ]
};
