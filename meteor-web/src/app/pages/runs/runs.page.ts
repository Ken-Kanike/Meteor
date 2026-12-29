import { DatePipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { forkJoin } from 'rxjs';
import { ApiService } from '../../core/api.service';
import { problemText } from '../../core/errors';
import { PlanSummary, Run } from '../../core/models';
import { StatusChip } from '../../shared/status-chip';
import { Icon } from '../../shared/icon';

@Component({
  selector: 'app-runs',
  imports: [DatePipe, RouterLink, MatButtonModule, StatusChip, Icon],
  template: `
    <div class="page">
      <header class="page-header">
        <div>
          <h1 class="page-title">Runs</h1>
          <p class="page-lead">Every load test you’ve started, newest first.</p>
        </div>
        <a mat-flat-button routerLink="/plans"><app-icon name="play" /> Start from a plan</a>
      </header>
      @if (error()) {
        <div class="notice bad" role="alert"><app-icon name="alert" /><p>{{ error() }}</p></div>
      }
      <section class="panel">
        <div class="panel-body flush">
          @if (!loaded()) {
            <p class="empty" role="status">{{ error() ? 'Your runs didn’t load. Reload the page to try again.' : 'Loading your runs…' }}</p>
          } @else if (runs().length === 0) {
            <div class="empty">
              <span class="empty-icon"><app-icon name="runs" [size]="22" /></span>
              <strong>No runs yet</strong>
              <p>Open a plan and press Start run. Your paired runner picks it up within seconds.</p>
            </div>
          } @else {
            <div class="table-wrap">
              <table class="table">
                <thead><tr><th>Plan</th><th>Status</th><th class="num">Users</th><th>Started</th><th>Ended</th></tr></thead>
                <tbody>
                  @for (run of runs(); track run.id) {
                    <tr>
                      <td><a [routerLink]="['/runs', run.id]">{{ planName(run.planId) }}</a></td>
                      <td><app-status-chip [status]="run.status" /></td>
                      <td class="num">{{ run.users }}</td>
                      <td class="muted">{{ run.createdAt | date: 'MMM d, HH:mm' }}</td>
                      <td class="muted">{{ run.endedAt ? (run.endedAt | date: 'MMM d, HH:mm') : '–' }}</td>
                    </tr>
                  }
                </tbody>
              </table>
            </div>
          }
        </div>
      </section>
    </div>
  `,
})
export class RunsPage {
  private readonly api = inject(ApiService);
  protected readonly runs = signal<Run[]>([]);
  /** True once the list has arrived, so an unfinished or failed load never reads as an empty list. */
  protected readonly loaded = signal(false);
  protected readonly plans = signal<PlanSummary[]>([]);
  protected readonly error = signal<string | null>(null);

  constructor() {
    forkJoin({ runs: this.api.runs(), plans: this.api.plans() }).subscribe({
      next: ({ runs, plans }) => {
        this.runs.set(runs);
        this.plans.set(plans);
        this.loaded.set(true);
      },
      error: (e) => this.error.set(problemText(e)),
    });
  }

  planName(id: string): string {
    return this.plans().find((p) => p.id === id)?.name ?? 'Deleted plan';
  }
}
