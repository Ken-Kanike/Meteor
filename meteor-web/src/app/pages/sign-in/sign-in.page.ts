import { Component, ElementRef, OnDestroy, afterNextRender, inject, input, signal, viewChild } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { Icon } from '../../shared/icon';
import { SpaceService } from '../../space/space.service';

/** Hosts Clerk's sign-in or sign-up form, which offers email and Google. */
@Component({
  selector: 'app-sign-in',
  imports: [RouterLink, Icon],
  template: `
    <section class="auth">
      <div class="auth-copy">
        <h1>{{ mode() === 'sign-in' ? 'Welcome back' : 'Start load testing for free' }}</h1>
        <p class="muted">
          {{ mode() === 'sign-in'
            ? 'Sign in with your email or Google account.'
            : 'Create an account with your email or Google. No card, no trial clock.' }}
        </p>
        <ul class="perks">
          <li><app-icon name="sparkles" /> Plans drafted from your OpenAPI spec</li>
          <li><app-icon name="terminal" /> Load sent from your own machine</li>
          <li><app-icon name="chart" /> Live charts and a plain-words report</li>
        </ul>
      </div>
      <div class="auth-card">
        @switch (state()) {
          @case ('loading') {
            <div class="placeholder" role="status"><span class="spinner"></span> Loading sign-in…</div>
          }
          @case ('not-configured') {
            <div class="notice warn" role="alert">
              <app-icon name="alert" />
              <p>Sign-in isn't set up on this server yet. Set <code>CLERK_PUBLISHABLE_KEY</code> on the web host and
                build again.</p>
            </div>
          }
          @case ('failed') {
            <div class="notice bad" role="alert">
              <app-icon name="alert" />
              <p>Sign-in could not load. Check your connection and reload the page.</p>
            </div>
          }
        }
        <div #mount class="clerk-mount"></div>
        <p class="switch">
          @if (mode() === 'sign-in') {
            New here? <a routerLink="/sign-up">Create an account</a>
          } @else {
            Already have an account? <a routerLink="/sign-in">Sign in</a>
          }
        </p>
      </div>
    </section>
  `,
  styles: `
    .auth {
      display: grid;
      grid-template-columns: minmax(0, 1fr) minmax(0, 26rem);
      gap: 3rem;
      align-items: center;
      max-width: 76rem;
      width: 100%;
      min-height: calc(100svh - var(--bar) - 5rem);
      margin: 0 auto;
      padding: 1rem var(--gutter) 3rem;
    }
    .auth-copy { align-self: end; padding: 1.5rem 1.75rem; border-radius: 16px; background: rgb(4 7 20 / 0.66); max-width: 30rem; }
    h1 { font-size: 2rem; font-weight: 600; margin-bottom: 0.6rem; }
    .perks { list-style: none; padding: 0; margin: 1.75rem 0 0; display: grid; gap: 0.8rem; }
    .perks li { display: flex; gap: 0.6rem; align-items: center; }
    .perks app-icon { color: var(--accent-text); }
    .auth-card { display: grid; justify-items: center; gap: 1rem; }
    .clerk-mount { width: 100%; display: flex; justify-content: center; min-height: 1px; }
    .placeholder {
      display: flex; gap: 0.6rem; align-items: center; color: var(--muted);
      padding: 3rem 1rem; border: 1px solid var(--border); border-radius: var(--radius);
      background: var(--surface); width: 100%; justify-content: center;
    }
    .switch { margin: 0; padding: 0.4rem 0.9rem; border-radius: 9px; background: rgb(4 7 20 / 0.7); }
    .spinner {
      width: 1rem; height: 1rem; border-radius: 50%;
      border: 2px solid var(--border-strong); border-top-color: var(--accent);
      animation: spin 0.8s linear infinite;
    }
    @keyframes spin { to { transform: rotate(360deg); } }
    @media (max-width: 820px) {
      .auth { grid-template-columns: 1fr; gap: 1.5rem; align-content: center; }
      .auth-copy { text-align: center; justify-self: center; background: none; padding: 0; }
      .perks { display: none; }
      h1 { font-size: 1.7rem; }
    }
  `,
})
export class SignInPage implements OnDestroy {
  readonly mode = input<'sign-in' | 'sign-up'>('sign-in');
  private readonly auth = inject(AuthService);
  private readonly mount = viewChild.required<ElementRef<HTMLDivElement>>('mount');
  protected readonly state = signal<'loading' | 'ready' | 'not-configured' | 'failed'>('loading');
  private mounted = false;

  constructor() {
    inject(SpaceService).shot.set('sign');
    afterNextRender(async () => {
      const state = await this.auth.ready();
      if (state === 'not-configured' || state === 'failed') {
        this.state.set(state);
        return;
      }
      this.mounted = await this.auth.mountSignIn(this.mount().nativeElement, this.mode());
      this.state.set(this.mounted ? 'ready' : 'failed');
    });
  }

  ngOnDestroy(): void {
    if (this.mounted) {
      this.auth.unmount(this.mount().nativeElement, this.mode());
    }
  }
}
