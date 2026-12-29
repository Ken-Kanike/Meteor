import { HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, from, switchMap, throwError } from 'rxjs';
import { AI_FIRST_HEADER, AI_PROVIDERS } from './ai-providers';
import { AuthService } from './auth.service';
import { KeyVault } from './key-vault.service';

/** Api calls that use AI, and so carry the person's own AI keys from this browser. */
const AI_CALLS = [
  /^\/api\/v1\/ai\//,
  /^\/api\/v1\/runs\/[^/]+\/report$/,
  /^\/api\/v1\/plans\/[^/]+\/explanation$/,
];

/**
 * Adds the Clerk session token to api calls, and the person's unlocked AI keys to the calls that use AI. Sends people
 * to the sign-in page when the api says their session has ended.
 */
export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const auth = inject(AuthService);
  const vault = inject(KeyVault);
  const router = inject(Router);
  if (!req.url.startsWith('/api/')) {
    return next(req);
  }
  const path = req.url.split('?')[0];
  const aiHeaders: Record<string, string> = {};
  if (AI_CALLS.some((pattern) => pattern.test(path))) {
    const keys = vault.keys();
    for (const { name, header } of AI_PROVIDERS) {
      const key = keys[name];
      if (key && !req.headers.has(header)) {
        aiHeaders[header] = key;
      }
    }
    const first = vault.first();
    if (first) {
      aiHeaders[AI_FIRST_HEADER] = first;
    }
  }
  return from(auth.token()).pipe(
    switchMap((token) =>
      next(
        req.clone({
          setHeaders: { ...aiHeaders, ...(token ? { Authorization: `Bearer ${token}` } : {}) },
        }),
      ),
    ),
    catchError((error) => {
      if (error?.status === 401) {
        router.navigateByUrl('/sign-in');
      }
      return throwError(() => error);
    }),
  );
};
