import { Injectable, computed, signal } from '@angular/core';
import { Clerk, ClerkUser, loadClerk } from './clerk';

export type AuthState = 'loading' | 'signed-out' | 'signed-in' | 'not-configured' | 'failed';

/** The signed-in person, as Clerk describes them. */
export interface Person {
  id: string;
  name: string;
  email: string | null;
  imageUrl: string | null;
}

/** Brand colours passed to Clerk's sign-in screens so they match the app. */
const APPEARANCE = {
  variables: {
    colorPrimary: '#f5f5f5',
    colorPrimaryForeground: '#0a0a0a',
    colorBackground: '#0b0b0b',
    colorForeground: '#f5f5f5',
    colorMuted: '#141414',
    colorMutedForeground: '#a3a3a3',
    colorNeutral: '#e5e5e5',
    colorInput: '#161616',
    colorInputForeground: '#f5f5f5',
    colorDanger: '#ff7b7b',
    colorSuccess: '#4fd18b',
    borderRadius: '0.625rem',
    fontFamily: "'Inter Variable', Inter, ui-sans-serif, system-ui, sans-serif",
  },
};

/**
 * Who is signed in. Sign-in is handled by Clerk (email or Google); the api checks the Clerk session token that
 * {@link token} returns on every call.
 */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private clerk: Clerk | null = null;
  private starting: Promise<AuthState> | null = null;
  private readonly current = signal<AuthState>('loading');
  private readonly who = signal<Person | null>(null);

  readonly state = this.current.asReadonly();
  readonly person = this.who.asReadonly();
  readonly signedIn = computed(() => this.current() === 'signed-in');

  /** Starts Clerk once; later calls reuse the answer. */
  ready(): Promise<AuthState> {
    this.starting ??= this.start();
    return this.starting;
  }

  /** The current Clerk session token, or null when signed out. Clerk refreshes it before it expires. */
  async token(): Promise<string | null> {
    await this.ready();
    return (await this.clerk?.session?.getToken()) ?? null;
  }

  /** Shows Clerk's sign-in form in a page element. */
  async mountSignIn(node: HTMLDivElement, mode: 'sign-in' | 'sign-up'): Promise<boolean> {
    if ((await this.ready()) === 'not-configured' || !this.clerk) {
      return false;
    }
    const props = {
      routing: 'hash',
      signInUrl: '/sign-in',
      signUpUrl: '/sign-up',
      fallbackRedirectUrl: '/dashboard',
      signInFallbackRedirectUrl: '/dashboard',
      signUpFallbackRedirectUrl: '/dashboard',
    };
    if (mode === 'sign-in') {
      this.clerk.mountSignIn(node, props);
    } else {
      this.clerk.mountSignUp(node, props);
    }
    return true;
  }

  unmount(node: HTMLDivElement, mode: 'sign-in' | 'sign-up'): void {
    if (mode === 'sign-in') {
      this.clerk?.unmountSignIn(node);
    } else {
      this.clerk?.unmountSignUp(node);
    }
  }

  /** Opens Clerk's account screen, where people change their email, password or connected Google account. */
  openAccount(): void {
    this.clerk?.openUserProfile();
  }

  async signOut(): Promise<void> {
    await this.clerk?.signOut({ redirectUrl: '/' });
    this.update(null);
  }

  private async start(): Promise<AuthState> {
    try {
      type Config = { clerkPublishableKey?: string };
      const config: Config = await fetch('/config.json', { cache: 'no-store' })
        .then((r) => (r.ok ? (r.json() as Promise<Config>) : {}))
        .catch(() => ({}));
      const key = config.clerkPublishableKey?.trim();
      if (!key) {
        this.current.set('not-configured');
        return 'not-configured';
      }
      this.clerk = await loadClerk(key, APPEARANCE);
      this.update(this.clerk.user ?? null);
      this.clerk.addListener(({ user }) => this.update(user ?? null));
    } catch (e) {
      console.error('Sign-in could not start', e);
      this.current.set('failed');
    }
    return this.current();
  }

  private update(user: ClerkUser | null): void {
    this.who.set(
      user
        ? {
            id: user.id,
            name: user.fullName || user.primaryEmailAddress?.emailAddress || 'You',
            email: user.primaryEmailAddress?.emailAddress ?? null,
            imageUrl: user.imageUrl || null,
          }
        : null,
    );
    this.current.set(user ? 'signed-in' : 'signed-out');
  }
}
