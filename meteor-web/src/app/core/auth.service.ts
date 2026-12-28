import { Injectable, computed, inject, signal } from '@angular/core';
import { Observable, catchError, map, of, tap } from 'rxjs';
import { ApiService } from './api.service';
import { Me } from './models';

/** Who is signed in. Sign-in itself is a full-page redirect to GitHub through the api. */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly api = inject(ApiService);
  private readonly current = signal<Me | null | undefined>(undefined);

  readonly me = this.current.asReadonly();
  readonly signedIn = computed(() => !!this.current());

  /** Loads the current user once; later calls reuse the answer. */
  load(): Observable<Me | null> {
    const known = this.current();
    if (known !== undefined) {
      return of(known);
    }
    return this.api.me().pipe(
      catchError(() => of(null)),
      tap((me) => this.current.set(me)),
    );
  }

  signIn(): void {
    window.location.href = '/oauth2/authorization/github';
  }

  signOut(): Observable<void> {
    return this.api.logout().pipe(
      catchError(() => of(undefined)),
      tap(() => this.current.set(null)),
      map(() => undefined),
    );
  }

  /** Called when the api answers 401, such as after the session expires. */
  forget(): void {
    this.current.set(null);
  }
}
