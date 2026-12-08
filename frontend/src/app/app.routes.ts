import { Routes } from '@angular/router';
import { signedIn, signedOut } from './core/guards';

export const routes: Routes = [
  {
    path: 'login',
    canActivate: [signedOut],
    loadComponent: () => import('./login/login').then((m) => m.Login),
    title: 'כניסה · ClinicDesk',
  },
  {
    path: 'patients',
    canActivate: [signedIn],
    loadComponent: () => import('./patients/patients').then((m) => m.PatientsPage),
    title: 'מטופלים · ClinicDesk',
  },
  {
    path: 'calendar',
    canActivate: [signedIn],
    loadComponent: () => import('./calendar/calendar').then((m) => m.CalendarPage),
    title: 'יומן · ClinicDesk',
  },
  { path: '', pathMatch: 'full', redirectTo: 'calendar' },
  { path: '**', redirectTo: 'calendar' },
];
