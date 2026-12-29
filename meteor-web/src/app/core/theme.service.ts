import { Injectable, computed, signal } from '@angular/core';

export type Theme = 'light' | 'dark';

/**
 * Light or dark for the signed-in app, following the system until the person picks one; their pick is kept in this
 * browser. Public pages are always dark, because they sit in front of the space scene.
 */
@Injectable({ providedIn: 'root' })
export class ThemeService {
  private readonly key = 'meteor-theme';
  private readonly choice = signal<Theme>(this.initial());
  private readonly publicPage = signal(true);
  readonly theme = computed<Theme>(() => (this.publicPage() ? 'dark' : this.choice()));

  constructor() {
    this.apply();
  }

  toggle(): void {
    const next: Theme = this.choice() === 'dark' ? 'light' : 'dark';
    this.choice.set(next);
    try {
      localStorage.setItem(this.key, next);
    } catch {
      // Private windows may refuse storage; the choice then lasts for this visit only.
    }
    this.apply();
  }

  /** Called on navigation, with whether the page is one anyone can open. */
  onPublicPage(value: boolean): void {
    this.publicPage.set(value);
    this.apply();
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
    return window.matchMedia?.('(prefers-color-scheme: light)').matches ? 'light' : 'dark';
  }

  private apply(): void {
    document.documentElement.dataset['theme'] = this.theme();
  }
}
