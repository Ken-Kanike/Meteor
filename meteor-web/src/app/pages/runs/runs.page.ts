import { DatePipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { MatCardModule } from '@angular/material/card';
import { forkJoin } from 'rxjs';
import { ApiService } from '../../core/api.service';
import { problemText } from '../../core/errors';
import { PlanSummary, Run } from '../../core/models';
import { StatusChip } from '../../shared/status-chip';

@Component({
  selector: 'app-runs',
  imports: [DatePipe, RouterLink, MatCardModule, StatusChip],
  template: `
    <h1 class="page-title">Runs</h1>
    @if (error()) {
      <p class="error" role="alert">{{ error() }}</p>
    }
    <mat-card appearance="outlined">
      <mat-card-content>
        @if (runs().length === 0) {
          <p class="muted">No runs yet. Start one from a plan's page.</p>
        } @else {
          <table class="list">
            <thead><tr><th>Plan</th><th>Status</th><th>Users</th><th>Started</th><th>Ended</th></tr></thead>
            <tbody>
              @for (run of runs(); track run.id) {
                <tr>
                  <td><a [routerLink]="['/runs', run.id]">{{ planName(run.planId) }}</a></td>
                  <td><app-status-chip [status]="run.status" /></td>
                  <td>{{ run.users }}</td>
                  <td>{{ run.createdAt | date: 'short' }}</td>
                  <td>{{ run.endedAt ? (run.endedAt | date: 'short') : '' }}</td>
                </tr>
              }
            </tbody>
          </table>
        }
      </mat-card-content>
    </mat-card>
  `,
  styles: `
    .list { width: 100%; border-collapse: collapse; }
    .list th, .list td { text-align: left; padding: 0.5rem; border-bottom: 1px solid var(--mat-sys-outline-variant); }
  `,
})
export class RunsPage {
  private readonly api = inject(ApiService);
  protected readonly runs = signal<Run[]>([]);
  protected readonly plans = signal<PlanSummary[]>([]);
  protected readonly error = signal<string | null>(null);

  constructor() {
    forkJoin({ runs: this.api.runs(), plans: this.api.plans() }).subscribe({
      next: ({ runs, plans }) => {
        this.runs.set(runs);
        this.plans.set(plans);
      },
      error: (e) => this.error.set(problemText(e)),
    });
  }

  planName(id: string): string {
    return this.plans().find((p) => p.id === id)?.name ?? 'Deleted plan';
  }
}
