import { HttpErrorResponse, HttpEventType, HttpInterceptorFn } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { finalize, tap } from 'rxjs';

/** How long an api call may take before the person is told the server is waking up. */
const PATIENCE_MS = 3500;
/** The host puts the server to sleep after 15 idle minutes; a recent answer means a slow call is only slow. */
const AWAKE_FOR_MS = 13 * 60_000;

/** Tracks slow api calls. The free server sleeps when nobody uses it and takes up to a minute to answer again. */
@Injectable({ providedIn: 'root' })
export class ServerWake {
  readonly waking = signal(false);
  private slow = 0;
  private lastAnswer = -Infinity;

  /** Starts timing one call and returns the function that ends it. */
  track(): (answered?: boolean) => void {
    let late = false;
    const timer = setTimeout(() => {
      if (Date.now() - this.lastAnswer < AWAKE_FOR_MS) {
        return;
      }
      late = true;
      this.slow++;
      this.waking.set(true);
    }, PATIENCE_MS);
    return (answered = true) => {
      clearTimeout(timer);
      if (answered) {
        this.lastAnswer = Date.now();
      }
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
  const end = inject(ServerWake).track();
  let answered = false;
  return next(req).pipe(
    tap({
      next: (event) => (answered ||= event.type === HttpEventType.Response),
      // Gateway errors come from the host in front of a sleeping server, not from the server.
      error: (e) => (answered = e instanceof HttpErrorResponse && e.status > 0 && e.status < 502),
    }),
    finalize(() => end(answered)),
  );
};
