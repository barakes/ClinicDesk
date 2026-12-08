import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { Auth } from './auth';

/** Pages behind the sign-in. */
export const signedIn: CanActivateFn = () =>
  inject(Auth).signedIn() || inject(Router).parseUrl('/login');

/** The sign-in page, only when not signed in. */
export const signedOut: CanActivateFn = () =>
  !inject(Auth).signedIn() || inject(Router).parseUrl('/patients');
