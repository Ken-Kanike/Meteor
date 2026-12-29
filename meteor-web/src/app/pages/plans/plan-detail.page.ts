import { Component, inject, input, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { ApiService } from '../../core/api.service';
import { problemText } from '../../core/errors';
import { Inspection, PlanView, Report, Runner } from '../../core/models';
import { MarkdownPipe } from '../../shared/markdown.pipe';
import { Icon } from '../../shared/icon';
import { KeyUnlock } from '../../shared/key-unlock';
import { KeyVault } from '../../core/key-vault.service';

@Component({
  selector: 'app-plan-detail',
  imports: [
    FormsModule,
    RouterLink,
    MatButtonModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    MarkdownPipe,
    Icon,
    KeyUnlock,
  ],
  templateUrl: './plan-detail.page.html',
  styleUrl: './plans.page.scss',
})
export class PlanDetailPage implements OnInit {
  private readonly api = inject(ApiService);
  protected readonly vault = inject(KeyVault);
  private readonly router = inject(Router);

  /** Plan id from the route. */
  readonly id = input.required<string>();

  protected readonly plan = signal<PlanView | null>(null);
  protected readonly inspection = signal<Inspection | null>(null);
  protected readonly explanation = signal<Report | null>(null);
  protected readonly runners = signal<Runner[]>([]);
  protected readonly error = signal<string | null>(null);
  protected readonly message = signal<string | null>(null);
  protected readonly busy = signal(false);
  protected planJson = '';
  protected runnerId: string | null = null;

  ngOnInit(): void {
    this.api.plan(this.id()).subscribe({
      next: (p) => {
        this.plan.set(p);
        this.planJson = p.planJson ? JSON.stringify(JSON.parse(p.planJson), null, 2) : '';
        if (p.source === 'JMX') {
          this.api.inspection(p.id).subscribe((i) => this.inspection.set(i));
        }
      },
      error: (e) => this.error.set(problemText(e)),
    });
    this.api.runners().subscribe((r) => this.runners.set(r.filter((x) => x.active)));
  }

  /** Downloads the plan as a .jmx file; the request needs the sign-in token, so it can't be a plain link. */
  download(): void {
    const name = (this.plan()?.name ?? 'plan').replace(/[^A-Za-z0-9._-]+/g, '-');
    this.api.exportJmx(this.id()).subscribe({
      next: (blob) => {
        const url = URL.createObjectURL(blob);
        const a = document.createElement('a');
        a.href = url;
        a.download = `${name}.jmx`;
        a.click();
        setTimeout(() => URL.revokeObjectURL(url), 1000);
      },
      error: (e) => this.fail(e),
    });
  }

  save(): void {
    const plan = this.plan();
    if (!plan) {
      return;
    }
    let compact: string;
    try {
      compact = JSON.stringify(JSON.parse(this.planJson));
    } catch {
      this.error.set('The plan is not valid JSON.');
      return;
    }
    this.start();
    this.api.updatePlan(plan.id, compact, plan.version).subscribe({
      next: (p) => {
        this.plan.set(p);
        this.done('Saved.');
      },
      error: (e) => this.fail(e),
    });
  }

  explain(): void {
    this.start();
    this.api.explain(this.id()).subscribe({
      next: (r) => {
        this.explanation.set(r);
        this.done(null);
      },
      error: (e) => this.fail(e),
    });
  }

  runIt(): void {
    this.start();
    this.api.startRun(this.id(), this.runnerId ?? undefined).subscribe({
      next: (run) => this.router.navigate(['/runs', run.id]),
      error: (e) => this.fail(e),
    });
  }

  remove(): void {
    if (!confirm('Delete this plan? Its past runs stay, but it can no longer be run.')) {
      return;
    }
    this.api.removePlan(this.id()).subscribe({
      next: () => this.router.navigateByUrl('/plans'),
      error: (e) => this.fail(e),
    });
  }

  private start(): void {
    this.error.set(null);
    this.message.set(null);
    this.busy.set(true);
  }

  private done(message: string | null): void {
    this.busy.set(false);
    this.message.set(message);
  }

  private fail(e: unknown): void {
    this.busy.set(false);
    this.error.set(problemText(e));
  }
}
