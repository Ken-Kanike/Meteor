import { DatePipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { ApiService } from '../../core/api.service';
import { problemText } from '../../core/errors';
import { Challenge, Target, VerificationMethod } from '../../core/models';
import { StatusChip } from '../../shared/status-chip';
import { Icon } from '../../shared/icon';

@Component({
  selector: 'app-hosts',
  imports: [
    DatePipe,
    FormsModule,
    MatButtonModule,
    MatButtonToggleModule,
    MatFormFieldModule,
    MatInputModule,
    StatusChip,
    Icon,
  ],
  templateUrl: './hosts.page.html',
  styleUrl: './hosts.page.scss',
})
export class HostsPage {
  private readonly api = inject(ApiService);

  protected readonly targets = signal<Target[]>([]);
  /** True once the list has arrived, so an unfinished or failed load never reads as an empty list. */
  protected readonly loaded = signal(false);
  protected readonly challenge = signal<Challenge | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly message = signal<{ text: string; found: boolean } | null>(null);
  protected readonly busy = signal(false);
  protected host = '';
  protected method: VerificationMethod = 'DNS';

  constructor() {
    this.refresh();
  }

  refresh(): void {
    this.api.targets().subscribe({
      next: (targets) => {
        this.targets.set(targets);
        this.loaded.set(true);
      },
      error: (e) => this.error.set(problemText(e)),
    });
  }

  start(): void {
    this.error.set(null);
    this.message.set(null);
    this.busy.set(true);
    this.api.startVerification(this.host.trim(), this.method).subscribe({
      next: (challenge) => {
        this.challenge.set(challenge);
        this.busy.set(false);
        this.refresh();
      },
      error: (e) => {
        this.error.set(problemText(e));
        this.busy.set(false);
      },
    });
  }

  check(target: Target): void {
    this.error.set(null);
    this.message.set(null);
    this.busy.set(true);
    this.api.verify(target.id).subscribe({
      next: (updated) => {
        this.busy.set(false);
        this.message.set(
          updated.status === 'VERIFIED'
            ? { found: true, text: `${updated.host} is verified. You can now test it.` }
            : {
                found: false,
                text: `The proof for ${updated.host} isn’t there yet. If you’ve just added it, wait a few minutes and check again.`,
              },
        );
        if (updated.status === 'VERIFIED') {
          this.challenge.set(null);
        }
        this.refresh();
      },
      error: (e) => {
        this.busy.set(false);
        this.error.set(problemText(e));
      },
    });
  }

  remove(target: Target): void {
    if (
      !confirm(`Remove ${target.host}? Plans that call it won't run until you verify it again.`)
    ) {
      return;
    }
    this.api.removeTarget(target.id).subscribe({
      next: () => this.refresh(),
      error: (e) => this.error.set(problemText(e)),
    });
  }

  copy(text: string): void {
    navigator.clipboard?.writeText(text);
    this.message.set({ found: true, text: 'Copied.' });
  }
}
