import { Injectable, NgZone, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { AuthService } from '../../core/auth.service';
import { ACTIVE_STATUSES, RunStatus, SecondMetrics } from '../../core/models';

/** One message from a run's live stream. */
export type LiveEvent =
  | { type: 'open' }
  | { type: 'status'; status: RunStatus; stopReason: string | null }
  | { type: 'metrics'; rows: SecondMetrics[] };

/**
 * Reads a run's server-sent event stream. The browser's EventSource can't send the Clerk token, so the stream is read
 * with fetch, and it reconnects after a drop. Each (re)connection is reported so the page can fill in missed seconds.
 */
@Injectable({ providedIn: 'root' })
export class LiveStream {
  private readonly zone = inject(NgZone);
  private readonly auth = inject(AuthService);

  open(url: string): Observable<LiveEvent> {
    return new Observable<LiveEvent>((subscriber) => {
      const controller = new AbortController();
      let stopped = false;
      const emit = (event: LiveEvent) => {
        this.zone.run(() => subscriber.next(event));
        // A finished run sends no more data, so there is nothing to reconnect for.
        if (event.type === 'status' && !ACTIVE_STATUSES.includes(event.status)) {
          stopped = true;
          controller.abort();
          this.zone.run(() => subscriber.complete());
        }
      };

      const connect = async (attempt: number): Promise<void> => {
        try {
          const token = await this.auth.token();
          const response = await fetch(url, {
            headers: { Accept: 'text/event-stream', ...(token ? { Authorization: `Bearer ${token}` } : {}) },
            signal: controller.signal,
          });
          if (!response.ok || !response.body) {
            if (response.status === 401 || response.status === 403 || response.status === 404) {
              this.zone.run(() => subscriber.complete());
              return;
            }
            throw new Error(`live stream answered ${response.status}`);
          }
          emit({ type: 'open' });
          attempt = 0;
          await this.read(response.body, emit);
        } catch {
          // Dropped or refused; retried below unless the page closed the stream.
        }
        if (controller.signal.aborted) {
          return;
        }
        if (!stopped) {
          setTimeout(() => connect(attempt + 1), Math.min(15000, 1000 * 2 ** attempt));
        }
      };

      connect(0);
      return () => {
        stopped = true;
        controller.abort();
      };
    });
  }

  private async read(body: ReadableStream<Uint8Array>, emit: (e: LiveEvent) => void): Promise<void> {
    const reader = body.getReader();
    const decoder = new TextDecoder();
    let buffer = '';
    for (;;) {
      const { value, done } = await reader.read();
      if (done) {
        return;
      }
      buffer += decoder.decode(value, { stream: true }).replace(/\r\n/g, '\n');
      let end: number;
      while ((end = buffer.indexOf('\n\n')) >= 0) {
        const block = buffer.slice(0, end);
        buffer = buffer.slice(end + 2);
        let event = 'message';
        const data: string[] = [];
        for (const line of block.split('\n')) {
          if (line.startsWith('event:')) {
            event = line.slice(6).trim();
          } else if (line.startsWith('data:')) {
            data.push(line.slice(5).replace(/^ /, ''));
          }
        }
        if (!data.length) {
          continue;
        }
        const payload = JSON.parse(data.join('\n'));
        if (event === 'status') {
          emit({ type: 'status', ...(payload as { status: RunStatus; stopReason: string | null }) });
        } else if (event === 'metrics') {
          emit({ type: 'metrics', rows: payload as SecondMetrics[] });
        }
      }
    }
  }
}
