import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, throwError } from 'rxjs';
import { Auth } from './auth';

/** Every call to the API carries the sign-in; a 401 means it's over, so back to signing in. */
export const withSignIn: HttpInterceptorFn = (request, next) => {
  const auth = inject(Auth);
  const token = auth.token();
  const signing = request.url === '/api/sessions' && request.method === 'POST';
  const sent =
    token && !signing
      ? request.clone({ setHeaders: { Authorization: `Bearer ${token}` } })
      : request;
  return next(sent).pipe(
    catchError((error: unknown) => {
      if (error instanceof HttpErrorResponse && error.status === 401 && token && !signing)
        auth.forget();
      return throwError(() => error);
    }),
  );
};
