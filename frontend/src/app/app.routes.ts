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
  {
    path: 'reminders',
    canActivate: [signedIn],
    loadComponent: () => import('./reminders/reminders').then((m) => m.RemindersPage),
    title: 'תזכורות · ClinicDesk',
  },
  {
    path: 'payments',
    canActivate: [signedIn],
    loadComponent: () => import('./payments/payments').then((m) => m.PaymentsPage),
    title: 'תשלומים · ClinicDesk',
  },
  // The patient's page from the link in a reminder: open to anyone with the link, no sign-in.
  {
    path: 'c/:token',
    loadComponent: () => import('./answer/answer').then((m) => m.AnswerPage),
    title: 'אישור הגעה',
  },
  { path: '', pathMatch: 'full', redirectTo: 'calendar' },
  { path: '**', redirectTo: 'calendar' },
];
