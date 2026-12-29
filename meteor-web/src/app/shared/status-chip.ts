import { Component, computed, input } from '@angular/core';

const TONE: Record<string, string> = {
  VERIFIED: 'good',
  DONE: 'good',
  RUNNING: 'busy',
  CLAIMED: 'busy',
  QUEUED: 'wait',
  PENDING: 'wait',
  STOPPING: 'wait',
  FAILED: 'bad',
  CANCELLED: 'quiet',
};

/** A small coloured label for a run or host status. */
@Component({
  selector: 'app-status-chip',
  template: `<span [class]="tone()"><span class="dot"></span>{{ label() }}</span>`,
  styles: `
    .chip {
      display: inline-flex;
      align-items: center;
      gap: 0.4rem;
      padding: 0.15rem 0.6rem;
      border-radius: 999px;
      font-size: 0.8rem;
      font-weight: 600;
      white-space: nowrap;
      background: var(--surface-3);
      color: var(--muted);
    }
    .dot { width: 0.4rem; height: 0.4rem; border-radius: 50%; background: currentColor; }
    .good { background: var(--good-soft); color: var(--good); }
    .busy { background: var(--accent-soft); color: var(--accent-text); }
    .busy .dot { animation: pulse 1.2s ease-in-out infinite; }
    .wait { background: var(--warn-soft); color: var(--warn); }
    .bad { background: var(--bad-soft); color: var(--bad); }
    @keyframes pulse { 50% { opacity: 0.3; } }
  `,
})
export class StatusChip {
  readonly status = input.required<string>();
  protected readonly tone = computed(() => 'chip ' + (TONE[this.status()] ?? 'quiet'));
  protected readonly label = computed(() => this.status().charAt(0) + this.status().slice(1).toLowerCase());
}
