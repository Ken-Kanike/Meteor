import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { map } from 'rxjs';
import { AuthService } from './auth.service';

/** Lets signed-in users through and sends everyone else to the start page. */
export const signedIn: CanActivateFn = () => {
  const auth = inject(AuthService);
  const router = inject(Router);
  return auth.load().pipe(map((me) => (me ? true : router.parseUrl('/'))));
};
