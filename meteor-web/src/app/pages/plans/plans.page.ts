import { DatePipe, NgTemplateOutlet } from '@angular/common';
import {
  Component,
  ElementRef,
  Injector,
  afterNextRender,
  inject,
  signal,
  viewChild,
} from '@angular/core';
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
import { PlanOutline } from '../../shared/plan-outline';
import { checkPlan } from '../../core/plan-check';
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
    NgTemplateOutlet,
    PlanOutline,
  ],
  templateUrl: './plans.page.html',
  styleUrl: './plans.page.scss',
})
export class PlansPage {
  private readonly api = inject(ApiService);
  private readonly router = inject(Router);
  private readonly injector = inject(Injector);
  private readonly ready = viewChild<ElementRef<HTMLElement>>('ready');

  protected readonly vault = inject(KeyVault);
  protected readonly plans = signal<PlanSummary[]>([]);
  /** True once the list has arrived, so an unfinished or failed load never reads as an empty list. */
  protected readonly loaded = signal(false);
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
  protected readonly planJson = signal(STARTER);
  /** What stopped the last save, shown beside the button that was pressed. */
  protected readonly saveError = signal<string | null>(null);
  /** Draft with AI, upload, or write it. */
  protected readonly tab = signal(0);
  protected jmxName = '';
  private jmxFile: File | null = null;

  constructor() {
    this.refresh();
    this.refreshAi();
  }

  protected show(tab: number): void {
    this.tab.set(tab);
    this.error.set(null);
    this.saveError.set(null);
  }

  refreshAi(): void {
    this.api.aiStatus().subscribe({ next: (s) => this.ai.set(s), error: () => this.ai.set(null) });
  }

  refresh(): void {
    this.api.plans().subscribe({
      next: (p) => {
        this.plans.set(p);
        this.loaded.set(true);
      },
      error: (e) => this.error.set(problemText(e)),
    });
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
            this.planJson.set(JSON.stringify(JSON.parse(d.plan), null, 2));
            this.busy.set(false);
            this.refreshAi();
            // The draft opens below the button, often off screen.
            afterNextRender(
              () => this.ready()?.nativeElement.scrollIntoView({ block: 'center', behavior: 'smooth' }),
              { injector: this.injector },
            );
          },
          error: (e) => this.fail(e),
        }),
    );
  }

  save(): void {
    const problem = checkPlan(this.planJson()).error;
    this.saveError.set(problem);
    if (problem) {
      return;
    }
    const compact = JSON.stringify(JSON.parse(this.planJson()));
    this.run(() =>
      this.api.createPlan(compact).subscribe({
        next: (p) => this.router.navigate(['/plans', p.id]),
        error: (e) => {
          this.busy.set(false);
          this.saveError.set(problemText(e));
        },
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
