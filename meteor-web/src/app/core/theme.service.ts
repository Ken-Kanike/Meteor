import { Injectable, signal } from '@angular/core';

export type Theme = 'light' | 'dark';

/** Light or dark, following the system until the person picks one; their pick is kept in this browser. */
@Injectable({ providedIn: 'root' })
export class ThemeService {
  private readonly key = 'meteor-theme';
  readonly theme = signal<Theme>(this.initial());

  constructor() {
    this.apply(this.theme());
  }

  toggle(): void {
    const next: Theme = this.theme() === 'dark' ? 'light' : 'dark';
    this.theme.set(next);
    try {
      localStorage.setItem(this.key, next);
    } catch {
      // Private windows may refuse storage; the choice then lasts for this visit only.
    }
    this.apply(next);
  }

  private initial(): Theme {
    try {
      const saved = localStorage.getItem(this.key);
      if (saved === 'light' || saved === 'dark') {
        return saved;
      }
    } catch {
      // Fall through to the system setting.
    }
    return window.matchMedia?.('(prefers-color-scheme: dark)').matches ? 'dark' : 'light';
  }

  private apply(theme: Theme): void {
    document.documentElement.dataset['theme'] = theme;
  }
}
