import { Injectable, NgZone, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { RunStatus, SecondMetrics } from '../../core/models';

/** One message from a run's live stream. */
export type LiveEvent =
  | { type: 'open' }
  | { type: 'status'; status: RunStatus; stopReason: string | null }
  | { type: 'metrics'; rows: SecondMetrics[] };

/**
 * Opens a run's server-sent event stream. The browser sends the session cookie because the stream is same-origin.
 */
@Injectable({ providedIn: 'root' })
export class LiveStream {
  private readonly zone = inject(NgZone);

  open(url: string): Observable<LiveEvent> {
    return new Observable<LiveEvent>((subscriber) => {
      const source = new EventSource(url);
      // Proxies may close long streams; the browser reconnects by itself, and each (re)connection is reported so
      // the page can fill in any seconds it missed.
      source.addEventListener('open', () => this.zone.run(() => subscriber.next({ type: 'open' })));
      source.addEventListener('status', (e) => {
        const data = JSON.parse((e as MessageEvent).data) as { status: RunStatus; stopReason: string | null };
        this.zone.run(() => subscriber.next({ type: 'status', ...data }));
      });
      source.addEventListener('metrics', (e) => {
        const rows = JSON.parse((e as MessageEvent).data) as SecondMetrics[];
        this.zone.run(() => subscriber.next({ type: 'metrics', rows }));
      });
      source.onerror = () => {
        if (source.readyState === EventSource.CLOSED) {
          this.zone.run(() => subscriber.complete());
        }
      };
      return () => source.close();
    });
  }
}
