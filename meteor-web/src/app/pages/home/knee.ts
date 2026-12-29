import { Component, computed, signal } from '@angular/core';

const MOST = 500;
/** The made-up API behind the demo: how long it works on a request, and how many it can finish in a second. */
const WORK_S = 0.09;
const PER_SECOND = 268;
const PAUSE_S = 1;

/** Response time with this many people, from the closed-system formula load testers use: users / throughput - pause. */
export function responseMs(users: number): number {
  const free = users / (WORK_S + PAUSE_S);
  const throughput = Math.pow(Math.pow(free, -9) + Math.pow(PER_SECOND, -9), -1 / 9);
  return (users / throughput - PAUSE_S) * 1000;
}

const W = 1000;
const H = 380;
const TOP = responseMs(MOST) * 1.08;
const x = (users: number) => (users / MOST) * W;
const y = (ms: number) => H - (ms / TOP) * H;

/** Lets a visitor add users to an example API and see the point where it stops keeping up. */
@Component({
  selector: 'app-knee',
  template: `
    <div class="say" aria-live="polite">
      <p class="big">
        <b>{{ users() }}</b> {{ users() === 1 ? 'user' : 'users' }}
      </p>
      <p class="big" [class.hot]="ms() > 300">
        <b>{{ ms() }}</b> ms
      </p>
      <p class="verdict">{{ verdict() }}</p>
    </div>
    <div class="plot">
      <svg viewBox="0 0 1000 380" preserveAspectRatio="none" aria-hidden="true">
        <path class="rest" [attr.d]="whole" />
        <path class="fill" [attr.d]="done() + 'V380H0Z'" />
        <path class="done" [class.hot]="ms() > 300" [attr.d]="done()" />
      </svg>
      <i class="dot" [class.hot]="ms() > 300" [style.left.%]="left()" [style.top.%]="top()"></i>
      <input
        type="range"
        min="1"
        [max]="most"
        [value]="users()"
        (input)="set($event)"
        aria-label="Users at once"
        [attr.aria-valuetext]="users() + ' users, ' + ms() + ' milliseconds'"
      />
    </div>
    <p class="hint">
      Drag across the chart to add users. This is an example API; a real run measures yours.
    </p>
  `,
  styleUrl: './knee.scss',
})
export class Knee {
  protected readonly most = MOST;
  protected readonly users = signal(120);
  protected readonly ms = computed(() => Math.round(responseMs(this.users())));
  protected readonly left = computed(() => (this.users() / MOST) * 100);
  protected readonly top = computed(() => (y(responseMs(this.users())) / H) * 100);
  protected readonly done = computed(() => this.line(this.users()));
  protected readonly whole = this.line(MOST);
  protected readonly verdict = computed(() => {
    const u = this.users();
    if (u < 230) return 'Plenty of room. Everyone gets an answer straight away.';
    if (u < 300) return 'Filling up. Answers are just starting to slow.';
    if (u < 400) return 'Past the limit. New requests now wait in line.';
    return 'Overloaded. Every extra user makes it slower for all of them.';
  });

  protected set(event: Event): void {
    this.users.set(Number((event.target as HTMLInputElement).value));
  }

  private line(to: number): string {
    let d = '';
    for (let u = 1; u < to; u += 4) {
      d += `${d ? 'L' : 'M'}${x(u).toFixed(1)} ${y(responseMs(u)).toFixed(1)}`;
    }
    return `${d || `M0 ${y(responseMs(1)).toFixed(1)}`}L${x(to).toFixed(1)} ${y(responseMs(to)).toFixed(1)}`;
  }
}
