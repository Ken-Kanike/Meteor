import { DatePipe } from '@angular/common';
import { Component, DestroyRef, OnInit, computed, inject, input, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { ApiService } from '../../core/api.service';
import { problemText } from '../../core/errors';
import { ACTIVE_STATUSES, Run, SecondMetrics } from '../../core/models';
import { LineChart } from '../../shared/line-chart';
import { StatusChip } from '../../shared/status-chip';
import { LiveStream } from './live-stream';
import { toSeries } from './run-series';

@Component({
  selector: 'app-run-detail',
  imports: [DatePipe, RouterLink, MatButtonModule, MatCardModule, LineChart, StatusChip],
  templateUrl: './run-detail.page.html',
  styleUrl: './run-detail.page.scss',
})
export class RunDetailPage implements OnInit {
  private readonly api = inject(ApiService);
  private readonly live = inject(LiveStream);
  private readonly destroyRef = inject(DestroyRef);

  /** Run id from the route. */
  readonly id = input.required<string>();

  protected readonly run = signal<Run | null>(null);
  protected readonly rows = signal<SecondMetrics[]>([]);
  protected readonly error = signal<string | null>(null);
  protected readonly series = computed(() => toSeries(this.rows()));
  protected readonly active = computed(() => !!this.run() && ACTIVE_STATUSES.includes(this.run()!.status));
  protected readonly latest = computed(() => {
    const s = this.series();
    const i = s.labels.length - 1;
    return i < 0 ? null : { p95: s.p95[i], rps: s.rps[i], errors: s.errorPercent[i] };
  });

  ngOnInit(): void {
    this.api.run(this.id()).subscribe({
      next: (run) => {
        this.run.set(run);
        if (ACTIVE_STATUSES.includes(run.status)) {
          this.follow();
        } else {
          this.loadHistory();
        }
      },
      error: (e) => this.error.set(problemText(e)),
    });
  }

  stop(): void {
    this.api.stopRun(this.id()).subscribe({
      next: (run) => this.run.set(run),
      error: (e) => this.error.set(problemText(e)),
    });
  }

  /** Loads stored seconds; toSeries keeps one copy per second, so overlap with live rows is harmless. */
  private loadHistory(): void {
    this.api.metrics(this.id()).subscribe((rows) => this.rows.update((now) => [...rows, ...now]));
  }

  private follow(): void {
    this.live
      .open(this.api.liveUrl(this.id()))
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((event) => {
        if (event.type === 'open') {
          this.loadHistory();
        } else if (event.type === 'metrics') {
          this.rows.update((now) => [...now, ...event.rows]);
        } else {
          this.run.update((run) => (run ? { ...run, status: event.status, stopReason: event.stopReason } : run));
        }
      });
  }
}
