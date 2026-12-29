import { HttpInterceptorFn } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { finalize } from 'rxjs';

/** How long an api call may take before the person is told the server is waking up. */
const PATIENCE_MS = 3500;

/** Tracks slow api calls. The free server sleeps when nobody uses it and takes up to a minute to answer again. */
@Injectable({ providedIn: 'root' })
export class ServerWake {
  readonly waking = signal(false);
  private slow = 0;

  /** Starts timing one call and returns the function that ends it. */
  track(): () => void {
    let late = false;
    const timer = setTimeout(() => {
      late = true;
      this.slow++;
      this.waking.set(true);
    }, PATIENCE_MS);
    return () => {
      clearTimeout(timer);
      if (late) {
        this.slow--;
        this.waking.set(this.slow > 0);
      }
    };
  }
}

/** Times quick api calls. Calls to AI models are slow by nature and have their own progress text. */
export const serverWakeInterceptor: HttpInterceptorFn = (req, next) => {
  if (!req.url.startsWith('/api/') || /\/(ai|report|explanation)(\/|$)/.test(req.url)) {
    return next(req);
  }
  return next(req).pipe(finalize(inject(ServerWake).track()));
};
