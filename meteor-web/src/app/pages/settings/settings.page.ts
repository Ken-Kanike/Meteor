import { DatePipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { problemText } from '../../core/errors';
import { AiKeyStatus, AiProviderName } from '../../core/models';
import { Icon } from '../../shared/icon';

interface ProviderInfo {
  name: AiProviderName;
  title: string;
  blurb: string;
  console: string;
  consoleLabel: string;
  prefix: string;
}

const PROVIDERS: ProviderInfo[] = [
  {
    name: 'gemini',
    title: 'Google Gemini',
    blurb: 'Tried first. A free key from Google AI Studio is enough.',
    console: 'https://aistudio.google.com/apikey',
    consoleLabel: 'Get a key in Google AI Studio',
    prefix: 'AIza…',
  },
  {
    name: 'groq',
    title: 'Groq',
    blurb: 'Used when Gemini has no key or can’t answer. Its free tier is fast.',
    console: 'https://console.groq.com/keys',
    consoleLabel: 'Get a key in the Groq console',
    prefix: 'gsk_…',
  },
];

/** Account details and the person's own AI keys. */
@Component({
  selector: 'app-settings',
  imports: [DatePipe, FormsModule, MatButtonModule, MatFormFieldModule, MatInputModule, Icon],
  templateUrl: './settings.page.html',
  styleUrl: './settings.page.scss',
})
export class SettingsPage {
  private readonly api = inject(ApiService);
  protected readonly auth = inject(AuthService);
  protected readonly providers = PROVIDERS;

  protected readonly status = signal<Record<string, AiKeyStatus>>({});
  protected readonly storageReady = signal(true);
  protected readonly loading = signal(true);
  protected readonly busy = signal<string | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly message = signal<{ provider: string; text: string; tone: 'good' | 'bad' } | null>(null);
  protected readonly editing = signal<string | null>(null);
  protected draft: Record<string, string> = { gemini: '', groq: '' };

  constructor() {
    this.load();
  }

  private load(): void {
    this.api.aiKeys().subscribe({
      next: (view) => {
        this.storageReady.set(view.storageReady);
        this.status.set(Object.fromEntries(view.keys.map((k) => [k.provider, k])));
        this.loading.set(false);
      },
      error: (e) => {
        this.error.set(problemText(e));
        this.loading.set(false);
      },
    });
  }

  saved(name: string): boolean {
    return !!this.status()[name]?.saved;
  }

  save(p: ProviderInfo): void {
    const key = this.draft[p.name].trim();
    if (!key) {
      return;
    }
    this.busy.set(p.name);
    this.error.set(null);
    this.message.set(null);
    this.api.saveAiKey(p.name, key).subscribe({
      next: (s) => {
        // The key leaves the page as soon as it is saved; the api never sends it back.
        this.draft[p.name] = '';
        this.status.update((all) => ({ ...all, [p.name]: s }));
        this.editing.set(null);
        this.busy.set(null);
        this.message.set({ provider: p.name, text: `${p.title} key saved.`, tone: 'good' });
      },
      error: (e) => {
        this.busy.set(null);
        this.message.set({ provider: p.name, text: problemText(e), tone: 'bad' });
      },
    });
  }

  check(p: ProviderInfo): void {
    this.busy.set(p.name);
    this.message.set(null);
    this.api.checkAiKey(p.name).subscribe({
      next: (r) => {
        this.busy.set(null);
        this.message.set(r.ok
          ? { provider: p.name, text: `${p.title} answered. The key works.`, tone: 'good' }
          : { provider: p.name, text: `${p.title} didn’t accept the key: ${r.reason}.`, tone: 'bad' });
      },
      error: (e) => {
        this.busy.set(null);
        this.message.set({ provider: p.name, text: problemText(e), tone: 'bad' });
      },
    });
  }

  remove(p: ProviderInfo): void {
    if (!confirm(`Remove your ${p.title} key from Meteor? AI requests will stop using it.`)) {
      return;
    }
    this.busy.set(p.name);
    this.message.set(null);
    this.api.removeAiKey(p.name).subscribe({
      next: () => {
        this.busy.set(null);
        this.status.update((all) => ({ ...all, [p.name]: { provider: p.name, saved: false, updatedAt: null } }));
        this.message.set({ provider: p.name, text: `${p.title} key removed.`, tone: 'good' });
      },
      error: (e) => {
        this.busy.set(null);
        this.message.set({ provider: p.name, text: problemText(e), tone: 'bad' });
      },
    });
  }

  cancel(p: ProviderInfo): void {
    this.draft[p.name] = '';
    this.editing.set(null);
  }
}
