import { DatePipe } from '@angular/common';
import { Component, OnInit, computed, inject, input, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { ApiService } from '../../core/api.service';
import { problemText } from '../../core/errors';
import { Report } from '../../core/models';
import { MarkdownPipe } from '../../shared/markdown.pipe';
import { Icon } from '../../shared/icon';
import { KeyUnlock } from '../../shared/key-unlock';
import { KeyVault } from '../../core/key-vault.service';

interface Facts {
  analysis: {
    totals: { samples: number; errorPercent: number; p95Ms: number };
    labels: { label: string; samples: number; errorPercent: number; p95Ms: number }[];
  };
  criteria: { metric: string; max: number; actual: number; passed: boolean }[];
}

@Component({
  selector: 'app-run-report',
  imports: [DatePipe, RouterLink, MatButtonModule, MarkdownPipe, Icon, KeyUnlock],
  templateUrl: './run-report.page.html',
  styleUrl: './run-detail.page.scss',
})
export class RunReportPage implements OnInit {
  private readonly api = inject(ApiService);
  protected readonly vault = inject(KeyVault);
  /** True while waiting for the person to unlock their keys or choose a plain report. */
  protected readonly waiting = signal(false);

  /** Run id from the route. */
  readonly id = input.required<string>();

  protected readonly report = signal<Report | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly writing = signal(false);
  protected readonly facts = computed<Facts | null>(() => {
    const r = this.report();
    try {
      return r ? (JSON.parse(r.facts) as Facts) : null;
    } catch {
      return null;
    }
  });

  ngOnInit(): void {
    this.api.report(this.id()).subscribe({
      next: (r) => this.report.set(r),
      // Saved keys that are still locked would be skipped, so ask first instead of writing a plain report.
      error: () =>
        this.vault.hasKeys() && !this.vault.ready() ? this.waiting.set(true) : this.write(),
    });
  }

  /** Whether the stored report is the plain one and an AI-written one is possible. */
  protected plain(): boolean {
    return this.report()?.model === 'meteor-template' && this.vault.hasKeys();
  }

  write(): void {
    this.waiting.set(false);
    this.error.set(null);
    this.writing.set(true);
    this.api.writeReport(this.id()).subscribe({
      next: (r) => {
        this.report.set(r);
        this.writing.set(false);
      },
      error: (e) => {
        this.error.set(problemText(e));
        this.writing.set(false);
      },
    });
  }
}
