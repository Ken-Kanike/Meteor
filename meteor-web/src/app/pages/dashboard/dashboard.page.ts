import { DatePipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { forkJoin } from 'rxjs';
import { ApiService } from '../../core/api.service';
import { problemText } from '../../core/errors';
import { PairedRunner, PlanSummary, Run, Runner, Target } from '../../core/models';
import { StatusChip } from '../../shared/status-chip';
import { Icon } from '../../shared/icon';
import { AuthService } from '../../core/auth.service';

@Component({
  selector: 'app-dashboard',
  imports: [DatePipe, FormsModule, RouterLink, MatButtonModule, MatFormFieldModule, MatInputModule, StatusChip, Icon],
  templateUrl: './dashboard.page.html',
  styleUrl: './dashboard.page.scss',
})
export class DashboardPage {
  private readonly api = inject(ApiService);
  protected readonly auth = inject(AuthService);
  protected readonly copied = signal(false);

  protected readonly targets = signal<Target[]>([]);
  protected readonly plans = signal<PlanSummary[]>([]);
  protected readonly runs = signal<Run[]>([]);
  protected readonly runners = signal<Runner[]>([]);
  protected readonly paired = signal<PairedRunner | null>(null);
  protected readonly error = signal<string | null>(null);
  /** True once the list has arrived, so an unfinished or failed load never reads as an empty list. */
  protected readonly loaded = signal(false);
  protected runnerName = 'My laptop';

  protected readonly verified = computed(() => this.targets().filter((t) => t.status === 'VERIFIED').length);
  protected readonly activeRunners = computed(() => this.runners().filter((r) => r.active));
  protected readonly steps = computed(() => [
    { done: this.verified() > 0, text: 'Prove you own a host', link: '/hosts' },
    { done: this.activeRunners().length > 0, text: 'Pair a runner on your machine', link: null },
    { done: this.plans().length > 0, text: 'Create or draft a plan', link: '/plans' },
    { done: this.runs().length > 0, text: 'Start your first run', link: '/plans' },
  ]);
  protected readonly doneCount = computed(() => this.steps().filter((s) => s.done).length);
  protected readonly apiOrigin = window.location.origin;

  constructor() {
    this.refresh();
  }

  refresh(): void {
    forkJoin({
      targets: this.api.targets(),
      plans: this.api.plans(),
      runs: this.api.runs(),
      runners: this.api.runners(),
    }).subscribe({
      next: (all) => {
        this.targets.set(all.targets);
        this.plans.set(all.plans);
        this.runs.set(all.runs);
        this.runners.set(all.runners);
        this.loaded.set(true);
      },
      error: (e) => this.error.set(problemText(e)),
    });
  }

  pair(): void {
    this.error.set(null);
    this.api.pairRunner(this.runnerName.trim() || 'Runner').subscribe({
      next: (paired) => {
        this.paired.set(paired);
        this.refresh();
      },
      error: (e) => this.error.set(problemText(e)),
    });
  }

  revoke(runner: Runner): void {
    if (!confirm(`Revoke ${runner.name}? It will stop receiving runs.`)) {
      return;
    }
    this.api.revokeRunner(runner.id).subscribe({
      next: () => this.refresh(),
      error: (e) => this.error.set(problemText(e)),
    });
  }

  firstName(name: string): string {
    return name.includes('@') ? name : name.split(' ')[0];
  }

  copy(text: string): void {
    navigator.clipboard?.writeText(text).then(() => {
      this.copied.set(true);
      setTimeout(() => this.copied.set(false), 2000);
    });
  }

  planName(id: string): string {
    return this.plans().find((p) => p.id === id)?.name ?? 'Deleted plan';
  }

  command(token: string): string {
    return `docker run --rm -e METEOR_RUNNER_TOKEN=${token} ghcr.io/ken-kanike/meteor-runner connect --api=${this.apiOrigin}`;
  }
}
