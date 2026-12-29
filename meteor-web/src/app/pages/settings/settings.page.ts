import { DatePipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { firstValueFrom } from 'rxjs';
import { AI_PROVIDERS, AiProvider, AiProviderName } from '../../core/ai-providers';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { problemText } from '../../core/errors';
import { KeyVault } from '../../core/key-vault.service';
import { Icon } from '../../shared/icon';

type Message = { provider: string; text: string; tone: 'good' | 'bad' } | null;

/** Account details, and the person's own AI keys, which live only in this browser. */
@Component({
  selector: 'app-settings',
  imports: [DatePipe, FormsModule, MatButtonModule, MatFormFieldModule, MatInputModule, Icon],
  templateUrl: './settings.page.html',
  styleUrl: './settings.page.scss',
})
export class SettingsPage {
  private readonly api = inject(ApiService);
  protected readonly auth = inject(AuthService);
  protected readonly vault = inject(KeyVault);
  protected readonly providers = AI_PROVIDERS;

  protected readonly busy = signal<string | null>(null);
  protected readonly message = signal<Message>(null);
  protected readonly vaultError = signal<string | null>(null);
  protected readonly editing = signal<string | null>(null);
  protected draft: Partial<Record<AiProviderName, string>> = {};
  protected passphrase = '';
  protected confirmPassphrase = '';

  saved(name: AiProviderName): string | null {
    return this.vault.saved()[name] ?? null;
  }

  /** Order only matters once there are two keys to choose between. */
  protected readonly severalKeys = computed(() => Object.keys(this.vault.saved()).length > 1);

  open(p: AiProvider): void {
    this.message.set(null);
    this.draft[p.name] = '';
    this.editing.set(p.name);
  }

  async createVault(): Promise<void> {
    this.vaultError.set(null);
    if (this.passphrase.length < 8) {
      this.vaultError.set('Use at least 8 characters.');
      return;
    }
    if (this.passphrase !== this.confirmPassphrase) {
      this.vaultError.set('The two passphrases don’t match.');
      return;
    }
    await this.guard('vault', () => this.vault.create(this.passphrase));
    this.passphrase = this.confirmPassphrase = '';
  }

  async unlock(): Promise<void> {
    this.vaultError.set(null);
    await this.guard('vault', () => this.vault.unlock(this.passphrase));
    this.passphrase = '';
  }

  forget(): void {
    if (
      confirm(
        'Remove every AI key and the passphrase from this browser? You can add them again at any time.',
      )
    ) {
      this.vault.forget();
      this.message.set(null);
    }
  }

  async save(p: AiProvider): Promise<void> {
    const key = this.draft[p.name]?.trim();
    if (!key) {
      return;
    }
    this.message.set(null);
    const ok = await this.guard(p.name, () => this.vault.save(p.name, key));
    if (ok) {
      this.draft[p.name] = '';
      this.editing.set(null);
      this.message.set({
        provider: p.name,
        text: `${p.title} key saved in this browser.`,
        tone: 'good',
      });
    }
  }

  async check(p: AiProvider): Promise<void> {
    const key = this.vault.keys()[p.name];
    if (!key) {
      return;
    }
    this.busy.set(p.name);
    this.message.set(null);
    try {
      const r = await firstValueFrom(this.api.checkAiKey(p.name, key));
      this.message.set(
        r.ok
          ? { provider: p.name, text: `${p.title} answered. The key works.`, tone: 'good' }
          : {
              provider: p.name,
              text: r.reason ?? 'The key could not be checked.',
              tone: 'bad',
            },
      );
    } catch (e) {
      this.message.set({ provider: p.name, text: problemText(e), tone: 'bad' });
    } finally {
      this.busy.set(null);
    }
  }

  async remove(p: AiProvider): Promise<void> {
    if (!confirm(`Remove your ${p.title} key from this browser?`)) {
      return;
    }
    if (await this.guard(p.name, () => this.vault.remove(p.name))) {
      this.message.set({
        provider: p.name,
        text: `${p.title} key removed from this browser.`,
        tone: 'good',
      });
    }
  }

  cancel(p: AiProvider): void {
    this.draft[p.name] = '';
    this.editing.set(null);
  }

  private async guard(name: string, work: () => Promise<void>): Promise<boolean> {
    this.busy.set(name);
    try {
      await work();
      return true;
    } catch (e) {
      const text = e instanceof Error ? e.message : 'Something went wrong.';
      if (name === 'vault') {
        this.vaultError.set(text);
      } else {
        this.message.set({ provider: name, text, tone: 'bad' });
      }
      return false;
    } finally {
      this.busy.set(null);
    }
  }
}
