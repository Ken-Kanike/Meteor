import { DatePipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatTabsModule } from '@angular/material/tabs';
import { ApiService } from '../../core/api.service';
import { problemText } from '../../core/errors';
import { AiStatus, Draft, PlanSummary } from '../../core/models';
import { Icon } from '../../shared/icon';
import { KeyUnlock } from '../../shared/key-unlock';
import { KeyVault } from '../../core/key-vault.service';

const STARTER = `{
  "name": "My first test",
  "load": { "users": 20, "rampUpSeconds": 30, "holdSeconds": 120 },
  "scenarios": [
    {
      "name": "Browse",
      "weight": 100,
      "steps": [
        { "name": "Home", "method": "GET", "url": "https://api.example.com/", "thinkTimeMs": 1000 }
      ]
    }
  ],
  "criteria": [
    { "metric": "P95_MS", "max": 800 },
    { "metric": "ERROR_RATE_PERCENT", "max": 1 }
  ]
}`;

@Component({
  selector: 'app-plans',
  imports: [
    DatePipe,
    FormsModule,
    RouterLink,
    MatButtonModule,
    MatFormFieldModule,
    MatInputModule,
    MatTabsModule,
    Icon,
    KeyUnlock,
  ],
  templateUrl: './plans.page.html',
  styleUrl: './plans.page.scss',
})
export class PlansPage {
  private readonly api = inject(ApiService);
  private readonly router = inject(Router);

  protected readonly vault = inject(KeyVault);
  protected readonly plans = signal<PlanSummary[]>([]);
  protected readonly ai = signal<AiStatus | null>(null);
  protected readonly draft = signal<Draft | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly busy = signal(false);

  protected spec = '';
  protected baseUrl = '';
  protected goal = '';
  protected users = 50;
  protected rampUpSeconds = 60;
  protected holdSeconds = 300;
  protected planJson = STARTER;
  protected jmxName = '';
  private jmxFile: File | null = null;

  constructor() {
    this.refresh();
    this.refreshAi();
  }

  refreshAi(): void {
    this.api.aiStatus().subscribe({ next: (s) => this.ai.set(s), error: () => this.ai.set(null) });
  }

  refresh(): void {
    this.api
      .plans()
      .subscribe({ next: (p) => this.plans.set(p), error: (e) => this.error.set(problemText(e)) });
  }

  async readSpec(event: Event): Promise<void> {
    const file = (event.target as HTMLInputElement).files?.[0];
    if (file) {
      this.spec = await file.text();
    }
  }

  draftPlan(): void {
    this.run(() =>
      this.api
        .draftPlan({
          spec: this.spec,
          baseUrl: this.baseUrl.trim() || undefined,
          goal: this.goal.trim() || undefined,
          users: this.users,
          rampUpSeconds: this.rampUpSeconds,
          holdSeconds: this.holdSeconds,
        })
        .subscribe({
          next: (d) => {
            this.draft.set(d);
            this.planJson = JSON.stringify(JSON.parse(d.plan), null, 2);
            this.busy.set(false);
            this.refreshAi();
          },
          error: (e) => this.fail(e),
        }),
    );
  }

  save(): void {
    let pretty: string;
    try {
      pretty = JSON.stringify(JSON.parse(this.planJson));
    } catch {
      this.error.set('The plan is not valid JSON.');
      return;
    }
    this.run(() =>
      this.api.createPlan(pretty).subscribe({
        next: (p) => this.router.navigate(['/plans', p.id]),
        error: (e) => this.fail(e),
      }),
    );
  }

  pickJmx(event: Event): void {
    this.jmxFile = (event.target as HTMLInputElement).files?.[0] ?? null;
    if (this.jmxFile && !this.jmxName) {
      this.jmxName = this.jmxFile.name.replace(/\.jmx$/i, '');
    }
  }

  upload(): void {
    if (!this.jmxFile) {
      this.error.set('Choose a .jmx file first.');
      return;
    }
    const file = this.jmxFile;
    this.run(() =>
      this.api.importJmx(file, this.jmxName).subscribe({
        next: (imported) => {
          this.busy.set(false);
          this.router.navigate(['/plans', imported.plan.id]);
        },
        error: (e) => this.fail(e),
      }),
    );
  }

  private run(start: () => void): void {
    this.error.set(null);
    this.busy.set(true);
    start();
  }

  private fail(e: unknown): void {
    this.busy.set(false);
    this.error.set(problemText(e));
  }
}
