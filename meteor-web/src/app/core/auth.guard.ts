import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthService } from './auth.service';

/** Lets signed-in people through and sends everyone else to the sign-in page. */
export const signedIn: CanActivateFn = async () => {
  const auth = inject(AuthService);
  const router = inject(Router);
  return (await auth.ready()) === 'signed-in' ? true : router.parseUrl('/sign-in');
};

/** Sends people who are already signed in from the start and sign-in pages to their dashboard. */
export const signedOut: CanActivateFn = async () => {
  const auth = inject(AuthService);
  const router = inject(Router);
  return (await auth.ready()) === 'signed-in' ? router.parseUrl('/dashboard') : true;
};
