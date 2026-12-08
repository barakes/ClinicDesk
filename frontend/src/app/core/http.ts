import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, throwError } from 'rxjs';
import { apiBase } from './api-base';
import { Auth } from './auth';

/**
 * Every call to the API goes to its address and carries the sign-in; a 401 means it's over, so back to signing in.
 * (The patient's answer page has no sign-in, and its calls go out the same way.)
 */
export const withSignIn: HttpInterceptorFn = (request, next) => {
  const auth = inject(Auth);
  const token = auth.token();
  const signing = request.url === '/api/sessions' && request.method === 'POST';
  // On Render the API has its own address; on your computer it's the page's own.
  const url = request.url.startsWith('/api/') ? apiBase() + request.url : request.url;
  const sent = request.clone({
    url,
    setHeaders: token && !signing ? { Authorization: `Bearer ${token}` } : {},
  });
  return next(sent).pipe(
    catchError((error: unknown) => {
      if (error instanceof HttpErrorResponse && error.status === 401 && token && !signing)
        auth.forget();
      return throwError(() => error);
    }),
  );
};
