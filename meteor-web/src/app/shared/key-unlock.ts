import { Component, inject, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { KeyVault } from '../core/key-vault.service';
import { Icon } from './icon';

/**
 * Shown where an AI feature needs the person's keys: unlocks them with the passphrase when they are saved in this
 * browser, or points to Settings when they are not.
 */
@Component({
  selector: 'app-key-unlock',
  imports: [FormsModule, RouterLink, MatButtonModule, MatFormFieldModule, MatInputModule, Icon],
  template: `
    @if (vault.state() === 'locked' && vault.hasKeys()) {
      <form class="notice info unlock" (ngSubmit)="unlock()" autocomplete="off">
        <app-icon name="key" />
        <div class="unlock-body">
          <p>
            Your AI keys are saved in this browser and locked. Enter your passphrase to use them.
          </p>
          <div class="form-row">
            <mat-form-field appearance="outline" class="grow" subscriptSizing="dynamic">
              <mat-label>Passphrase</mat-label>
              <input
                matInput
                type="password"
                name="passphrase"
                [(ngModel)]="passphrase"
                autocomplete="current-password"
              />
            </mat-form-field>
            <button mat-flat-button type="submit" [disabled]="busy() || !passphrase">
              {{ busy() ? 'Unlocking…' : 'Unlock' }}
            </button>
          </div>
          @if (error()) {
            <p class="error small" role="alert">{{ error() }}</p>
          }
        </div>
      </form>
    } @else if (!vault.ready()) {
      <div class="notice info">
        <app-icon name="key" />
        <p>
          Add your own free Gemini or Groq key in <a routerLink="/settings">Settings</a> to use AI.
          It stays in this browser and is sent only with your AI requests.
        </p>
      </div>
    }
  `,
  styles: `
    .unlock-body {
      display: grid;
      gap: 0.6rem;
      flex: 1;
    }
    .unlock button {
      margin-top: 0.2rem;
    }
  `,
})
export class KeyUnlock {
  protected readonly vault = inject(KeyVault);
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);
  protected passphrase = '';
  readonly unlocked = output<void>();

  async unlock(): Promise<void> {
    this.busy.set(true);
    this.error.set(null);
    try {
      await this.vault.unlock(this.passphrase);
      this.passphrase = '';
      this.unlocked.emit();
    } catch (e) {
      this.error.set(e instanceof Error ? e.message : 'Could not unlock.');
    } finally {
      this.busy.set(false);
    }
  }
}
