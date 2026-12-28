import { HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, throwError } from 'rxjs';
import { AuthService } from './auth.service';

/** Sends the user back to the start page when the session has ended. */
export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const auth = inject(AuthService);
  const router = inject(Router);
  return next(req).pipe(
    catchError((error) => {
      if (error?.status === 401 && !req.url.endsWith('/me')) {
        auth.forget();
        router.navigateByUrl('/');
      }
      return throwError(() => error);
    }),
  );
};
