import { Component, DestroyRef, inject, signal } from '@angular/core';

type State = 'checking' | 'waking' | 'online' | 'offline';

const TITLE: Record<State, string> = {
  checking: 'Contacting the server',
  waking: 'Server is waking up',
  online: 'Server is online',
  offline: 'Server is not answering',
};

/**
 * Shows whether Meteor's server is up, measured from this browser. The check also wakes the free server, which sleeps
 * when idle, so it is ready by the time someone signs in.
 */
@Component({
  selector: 'app-api-status',
  template: `
    <div class="text" role="status">
      <span class="live" [class.on]="state() === 'online'" [class.bad]="state() === 'offline'"
        >Live status</span
      >
      <strong>{{ title() }}</strong>
      <small>{{ detail() }}</small>
    </div>
    <svg viewBox="0 0 120 84" aria-hidden="true">
      <defs>
        <radialGradient id="moon" cx=".3" cy=".3" r=".85">
          <stop offset="0" stop-color="#dfe6fb" />
          <stop offset=".55" stop-color="#8b93b5" />
          <stop offset="1" stop-color="#1a2040" />
        </radialGradient>
      </defs>
      <path id="route" d="M4 74C34 76 38 34 80 34" />
      <circle cx="92" cy="34" r="25" fill="url(#moon)" />
      <g fill="#6f789d" opacity=".5">
        <circle cx="84" cy="25" r="5" />
        <circle cx="99" cy="38" r="6.5" />
        <circle cx="86" cy="44" r="3.4" />
        <circle cx="101" cy="22" r="2.6" />
      </g>
      <circle r="2.6" class="probe">
        <animateMotion dur="4.5s" repeatCount="indefinite" path="M4 74C34 76 38 34 66 34" />
      </circle>
    </svg>
  `,
  styles: `
    :host {
      display: flex;
      justify-content: space-between;
      align-items: center;
      gap: 1rem;
      width: 19rem;
      padding: 1.1rem 1rem 1.1rem 1.25rem;
      border: 1px solid rgb(150 170 255 / 0.2);
      border-radius: 14px;
      background: rgb(6 10 26 / 0.62);
    }
    .text {
      display: grid;
      gap: 0.35rem;
    }
    .live {
      display: flex;
      align-items: center;
      gap: 0.45rem;
      color: #a9b8ff;
      font-size: 0.72rem;
      font-weight: 600;
      letter-spacing: 0.08em;
      text-transform: uppercase;
    }
    .live::before {
      content: '';
      width: 6px;
      height: 6px;
      border-radius: 50%;
      background: #ffc56e;
      box-shadow: 0 0 10px currentColor;
    }
    .live.on::before {
      background: #62e6ad;
    }
    .live.bad::before {
      background: #ff8a93;
    }
    strong {
      font: 600 0.98rem/1.3 var(--display);
      color: #fff;
    }
    small {
      color: #a7b1d6;
      font-size: 0.82rem;
      line-height: 1.4;
    }
    svg {
      width: 7rem;
      flex: none;
    }
    path {
      fill: none;
      stroke: #8b9cff;
      stroke-width: 1.2;
      stroke-dasharray: 2 4;
      opacity: 0.75;
    }
    .probe {
      fill: #fff;
      filter: drop-shadow(0 0 4px #8fb0ff);
    }
    @media (prefers-reduced-motion: reduce) {
      .probe {
        display: none;
      }
    }
  `,
})
export class ApiStatus {
  protected readonly state = signal<State>('checking');
  protected readonly detail = signal('Checking from your browser');
  protected readonly title = () => TITLE[this.state()];

  constructor() {
    const controller = new AbortController();
    inject(DestroyRef).onDestroy(() => controller.abort());
    void this.check(controller.signal);
  }

  private async check(signal: AbortSignal): Promise<void> {
    const waking = setTimeout(() => {
      this.state.set('waking');
      this.detail.set('It sleeps when idle. This can take a minute.');
    }, 2500);
    const started = performance.now();
    try {
      const response = await fetch('/.well-known/meteor-keys', { cache: 'no-store', signal });
      if (!response.ok) {
        throw new Error(`answered ${response.status}`);
      }
      this.state.set('online');
      const ms = Math.round(performance.now() - started);
      this.detail.set(
        `Answered your browser in ${ms < 1000 ? `${ms} ms` : `${(ms / 1000).toFixed(1)} s`}`,
      );
    } catch {
      if (!signal.aborted) {
        this.state.set('offline');
        this.detail.set('Reload the page to try again.');
      }
    } finally {
      clearTimeout(waking);
    }
  }
}
