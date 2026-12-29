/** The parts of Clerk's browser SDK that Meteor uses. Clerk ships no Angular SDK, so the web app loads clerk-js. */
export interface ClerkUser {
  id: string;
  fullName: string | null;
  imageUrl: string;
  primaryEmailAddress: { emailAddress: string } | null;
}

export interface ClerkSession {
  getToken(): Promise<string | null>;
}

export interface ClerkResources {
  user?: ClerkUser | null;
  session?: ClerkSession | null;
}

export interface Clerk {
  loaded: boolean;
  user: ClerkUser | null | undefined;
  session: ClerkSession | null | undefined;
  load(options?: Record<string, unknown>): Promise<void>;
  addListener(listener: (resources: ClerkResources) => void): () => void;
  mountSignIn(node: HTMLDivElement, props?: Record<string, unknown>): void;
  unmountSignIn(node: HTMLDivElement): void;
  mountSignUp(node: HTMLDivElement, props?: Record<string, unknown>): void;
  unmountSignUp(node: HTMLDivElement): void;
  openUserProfile(props?: Record<string, unknown>): void;
  signOut(options?: { redirectUrl?: string }): Promise<void>;
}

declare global {
  interface Window {
    Clerk?: Clerk;
    __internal_ClerkUICtor?: unknown;
  }
}

/**
 * Finds the Clerk Frontend API host inside a publishable key. The key is `pk_test_` or `pk_live_` followed by the
 * base64 of the host and a `$`. Returns null for anything else, so a bad key can never point a script tag elsewhere.
 */
export function frontendApiHost(publishableKey: string): string | null {
  const match = /^pk_(test|live)_([A-Za-z0-9+/=]+)$/.exec(publishableKey.trim());
  if (!match) {
    return null;
  }
  let decoded: string;
  try {
    decoded = atob(match[2]);
  } catch {
    return null;
  }
  if (!decoded.endsWith('$')) {
    return null;
  }
  const host = decoded.slice(0, -1);
  return /^[a-z0-9]([a-z0-9-]*[a-z0-9])?(\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)+$/i.test(host) ? host : null;
}

function addScript(src: string, attributes: Record<string, string> = {}): Promise<void> {
  return new Promise((resolve, reject) => {
    const script = document.createElement('script');
    script.src = src;
    script.async = true;
    script.crossOrigin = 'anonymous';
    Object.entries(attributes).forEach(([name, value]) => script.setAttribute(name, value));
    script.onload = () => resolve();
    script.onerror = () => reject(new Error(`could not load ${src}`));
    document.head.appendChild(script);
  });
}

/** Loads Clerk's UI bundle and SDK from the instance's own Frontend API, then starts Clerk. */
export async function loadClerk(publishableKey: string, appearance: Record<string, unknown>): Promise<Clerk> {
  const host = frontendApiHost(publishableKey);
  if (!host) {
    throw new Error('the Clerk publishable key is not valid');
  }
  await addScript(`https://${host}/npm/@clerk/ui@1/dist/ui.browser.js`);
  await addScript(`https://${host}/npm/@clerk/clerk-js@6/dist/clerk.browser.js`, {
    'data-clerk-publishable-key': publishableKey,
  });
  const clerk = window.Clerk;
  if (!clerk) {
    throw new Error('Clerk did not start');
  }
  await clerk.load({ ui: { ClerkUI: window.__internal_ClerkUICtor }, appearance });
  return clerk;
}
