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
  template: `<span class="chip" [class]="tone()">{{ label() }}</span>`,
  styles: `
    .chip {
      display: inline-block;
      padding: 0.1rem 0.6rem;
      border-radius: 999px;
      font: var(--mat-sys-label-medium);
      background: var(--mat-sys-surface-container-high);
    }
    .good { background: #d7f5dd; color: #0b5d1e; }
    .busy { background: var(--mat-sys-primary-container); color: var(--mat-sys-on-primary-container); }
    .wait { background: #fff1c7; color: #6b4e00; }
    .bad { background: var(--mat-sys-error-container); color: var(--mat-sys-on-error-container); }
    .quiet { color: var(--mat-sys-on-surface-variant); }
  `,
})
export class StatusChip {
  readonly status = input.required<string>();
  protected readonly tone = computed(() => 'chip ' + (TONE[this.status()] ?? 'quiet'));
  protected readonly label = computed(() => this.status().charAt(0) + this.status().slice(1).toLowerCase());
}
