import { Component, computed, input } from '@angular/core';
import { checkPlan } from '../core/plan-check';
import { Icon } from './icon';

/** Shows what the plan being edited would do: its load over time, in a picture and in words, and any limits it breaks. */
@Component({
  selector: 'app-plan-outline',
  imports: [Icon],
  template: `
    @if (check().load; as load) {
      <div class="outline">
        <svg viewBox="0 0 160 48" preserveAspectRatio="none" aria-hidden="true">
          <path [attr.d]="shape() + 'V47H1Z'" class="area" />
          <path [attr.d]="shape()" class="edge" />
        </svg>
        <p>
          <strong>{{ load.users }} {{ load.users === 1 ? 'user' : 'users' }}</strong>
          added over {{ span(load.rampUpSeconds) }}, then held for {{ span(load.holdSeconds) }}.
          @if (check().hosts.length) {
            Sends {{ check().requests }}
            {{ check().requests === 1 ? 'kind of request' : 'kinds of request' }} to
            {{ check().hosts.join(', ') }}.
          }
        </p>
      </div>
    }
    @for (warning of check().warnings; track warning) {
      <div class="notice warn" role="status">
        <app-icon name="alert" />
        <p>{{ warning }} You can save it, but it won’t start.</p>
      </div>
    }
  `,
  styles: `
    :host {
      display: grid;
      gap: 0.75rem;
    }
    :host:empty {
      display: none;
    }
    .outline {
      display: flex;
      align-items: center;
      gap: 1.1rem;
    }
    svg {
      width: 8rem;
      height: 2.6rem;
      flex: none;
    }
    path {
      vector-effect: non-scaling-stroke;
    }
    .area {
      fill: var(--surface-3);
    }
    .edge {
      fill: none;
      stroke: var(--text);
      stroke-width: 1.5;
    }
    p {
      margin: 0;
      color: var(--muted);
      font-size: 0.92rem;
    }
    strong {
      color: var(--text);
    }
  `,
})
export class PlanOutline {
  readonly json = input.required<string>();
  protected readonly check = computed(() => checkPlan(this.json()));
  /** Users over time: the climb, then the hold. */
  protected readonly shape = computed(() => {
    const load = this.check().load;
    const total = load ? load.rampUpSeconds + load.holdSeconds : 0;
    const climb = load && total > 0 ? 1 + (load.rampUpSeconds / total) * 158 : 1;
    return `M1 47L${climb.toFixed(1)} 3H159`;
  });

  protected span(seconds: number): string {
    return seconds >= 120 && seconds % 60 === 0 ? `${seconds / 60} minutes` : `${seconds} seconds`;
  }
}
