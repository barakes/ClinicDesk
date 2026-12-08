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
  { path: '', pathMatch: 'full', redirectTo: 'patients' },
  { path: '**', redirectTo: 'patients' },
];
