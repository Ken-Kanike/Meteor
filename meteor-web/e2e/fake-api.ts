import { Page, Route } from '@playwright/test';

/** The Clerk Frontend API host encoded in the fake publishable key. */
const CLERK_HOST = 'fake-meteor.clerk.accounts.dev';

/**
 * A stand-in for Clerk's browser SDK, served in place of clerk.browser.js. Its sign-in form is one button that signs
 * in as a test person, and its session token is a fixed string the fake api checks for.
 */
const FAKE_CLERK = `(() => {
  const listeners = [];
  const signedIn = () => localStorage.getItem('fake-clerk-user') === '1';
  window.Clerk = {
    loaded: false,
    get user() {
      return signedIn()
        ? { id: 'user_test', fullName: 'Ada Tester', imageUrl: '', primaryEmailAddress: { emailAddress: 'ada@example.com' } }
        : null;
    },
    get session() {
      return signedIn() ? { getToken: async () => 'fake-session-token' } : null;
    },
    async load() { this.loaded = true; },
    addListener(fn) { listeners.push(fn); return () => {}; },
    mountSignIn(node) {
      node.innerHTML = '<button type="button">Continue with Google</button>';
      node.querySelector('button').onclick = () => {
        localStorage.setItem('fake-clerk-user', '1');
        location.href = '/dashboard';
      };
    },
    unmountSignIn(node) { node.innerHTML = ''; },
    mountSignUp(node) { this.mountSignIn(node); },
    unmountSignUp(node) { node.innerHTML = ''; },
    openUserProfile() {},
    async signOut() {
      localStorage.removeItem('fake-clerk-user');
      listeners.forEach((fn) => fn({ user: null, session: null }));
    },
  };
})();`;

/** A small in-memory stand-in for the Meteor api and Clerk, enough to click through the app. */
export class FakeApi {
  signedIn = true;
  aiKeys: Record<string, { provider: string; saved: boolean; updatedAt: string | null }> = {
    gemini: { provider: 'gemini', saved: false, updatedAt: null },
    groq: { provider: 'groq', saved: false, updatedAt: null },
  };
  savedKeys: Record<string, string> = {};
  tokens: (string | null)[] = [];
  targets: Record<string, unknown>[] = [];
  plans: Record<string, unknown>[] = [];
  runs: Record<string, unknown>[] = [];
  runners: Record<string, unknown>[] = [{ id: 'r1', name: 'Laptop', version: '0.1.0', lastSeenAt: null, active: true }];
  requests: { method: string; path: string; body: unknown }[] = [];

  /** Fills the account with a little of everything, for screenshots. */
  seed(): this {
    this.targets = [
      { id: 't1', host: 'shop.example.com', method: 'DNS', status: 'VERIFIED', expiresAt: '2027-02-10T00:00:00Z' },
      { id: 't2', host: 'api.staging.example.com', method: 'FILE', status: 'PENDING', expiresAt: null },
    ];
    this.plans = [
      { id: 'p1', name: 'Checkout during a sale', source: 'AI', version: 3, updatedAt: '2027-01-10T10:00:00Z',
        planJson: JSON.stringify({ name: 'Checkout during a sale', load: { users: 50, rampUpSeconds: 60, holdSeconds: 300 },
          scenarios: [{ name: 'browse', weight: 100, steps: [{ name: 'List', method: 'GET', url: 'https://shop.example.com/api/products' }] }] }) },
      { id: 'p2', name: 'Legacy search test', source: 'JMX', version: 0, updatedAt: '2027-01-08T09:00:00Z', planJson: null },
    ];
    this.runners = [{ id: 'r1', name: 'Laptop', version: '0.1.0', lastSeenAt: '2027-01-10T10:05:00Z', active: true }];
    this.runs = [
      { id: 'run1', planId: 'p1', runnerId: 'r1', status: 'DONE', users: 50, rampUpSeconds: 60, holdSeconds: 300, stopReason: null,
        createdAt: '2027-01-10T10:00:00Z', startedAt: '2027-01-10T10:00:05Z', endedAt: '2027-01-10T10:06:05Z' },
      { id: 'run2', planId: 'p1', runnerId: 'r1', status: 'FAILED', users: 200, rampUpSeconds: 30, holdSeconds: 120,
        stopReason: 'error rate above 5%', createdAt: '2027-01-09T16:00:00Z', startedAt: '2027-01-09T16:00:04Z', endedAt: '2027-01-09T16:01:10Z' },
    ];
    return this;
  }

  async install(page: Page): Promise<void> {
    if (this.signedIn) {
      await page.addInitScript(() => localStorage.setItem('fake-clerk-user', '1'));
    }
    await page.route('**/config.json', (route) =>
      route.fulfill({
        contentType: 'application/json',
        body: JSON.stringify({ clerkPublishableKey: 'pk_test_' + Buffer.from(CLERK_HOST + '$').toString('base64') }),
      }),
    );
    await page.route(`https://${CLERK_HOST}/**`, (route) => {
      const url = route.request().url();
      const body = url.includes('/@clerk/ui@') ? 'window.__internal_ClerkUICtor = function () {};' : FAKE_CLERK;
      return route.fulfill({
        contentType: 'application/javascript',
        headers: { 'Access-Control-Allow-Origin': '*' },
        body,
      });
    });
    await page.route('**/api/v1/**', (route) => this.handle(route));
  }

  private json(route: Route, body: unknown, status = 200) {
    return route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });
  }

  private async handle(route: Route) {
    const request = route.request();
    const path = new URL(request.url()).pathname.replace('/api/v1', '');
    const method = request.method();
    const body = request.postData() ? safeJson(request.postData()!) : null;
    this.requests.push({ method, path, body });
    const auth = request.headers()['authorization'] ?? null;
    this.tokens.push(auth);
    if (auth !== 'Bearer fake-session-token') {
      return this.json(route, {}, 401);
    }

    if (path === '/me') return this.json(route, { id: 'u1', login: 'ada@example.com', displayName: 'Ada Tester' });
    if (path === '/settings/ai-keys' && method === 'GET') {
      return this.json(route, { storageReady: true, keys: [this.aiKeys['gemini'], this.aiKeys['groq']] });
    }
    const keyPath = /^\/settings\/ai-keys\/(gemini|groq)(\/check)?$/.exec(path);
    if (keyPath && method === 'PUT') {
      this.savedKeys[keyPath[1]] = (body as { apiKey: string }).apiKey;
      this.aiKeys[keyPath[1]] = { provider: keyPath[1], saved: true, updatedAt: '2027-01-10T10:00:00Z' };
      return this.json(route, this.aiKeys[keyPath[1]]);
    }
    if (keyPath && method === 'DELETE') {
      delete this.savedKeys[keyPath[1]];
      this.aiKeys[keyPath[1]] = { provider: keyPath[1], saved: false, updatedAt: null };
      return route.fulfill({ status: 204 });
    }
    if (keyPath && method === 'POST' && keyPath[2]) return this.json(route, { ok: true, reason: null });
    if (path === '/targets' && method === 'GET') return this.json(route, this.targets);
    if (path === '/targets' && method === 'POST') {
      const target = { id: 't1', host: (body as { host: string }).host, method: 'DNS', status: 'PENDING' };
      this.targets = [target];
      return this.json(route, { target, challenge: 'meteor-verify=demo', instructions: 'Add this TXT record.' }, 201);
    }
    if (path === '/targets/t1/verify') {
      this.targets = this.targets.map((t) => ({ ...t, status: 'VERIFIED', expiresAt: '2027-02-10T00:00:00Z' }));
      return this.json(route, this.targets[0]);
    }
    if (path === '/plans' && method === 'GET') return this.json(route, this.plans);
    if (path === '/plans' && method === 'POST') {
      const plan = { id: 'p1', name: JSON.parse(String(body ? JSON.stringify(body) : '{}')).name ?? 'Plan', source: 'MANUAL', version: 0, updatedAt: '2027-01-10T10:00:00Z', planJson: JSON.stringify(body) };
      this.plans = [plan];
      return this.json(route, plan, 201);
    }
    if (path === '/plans/p1') return this.json(route, this.plans[0]);
    if (path === '/plans/p2') return this.json(route, this.plans[1]);
    if (path === '/plans/p2/inspection') {
      return this.json(route, { hosts: ['legacy.example.com'], runsScripts: true,
        findings: [{ kind: 'SCRIPT_ELEMENT', element: 'Login script', detail: 'runs a JSR223 script, so it needs a runner started with --allow-scripts' }] });
    }
    if (path === '/ai/status') return this.json(route, { available: true, remainingToday: 20, providers: { gemini: 'CLOSED' } });
    if (path === '/ai/plan-drafts') {
      return this.json(route, {
        plan: JSON.stringify({ name: 'Drafted shop test', load: { users: 50, rampUpSeconds: 60, holdSeconds: 300 },
          scenarios: [{ name: 'browse', weight: 100, steps: [{ name: 'List', method: 'GET', url: 'https://shop.example.com/api/products' }] }] }),
        notes: ['Prove you own shop.example.com before running this plan.'], provider: 'gemini', model: 'gemini-2.5-flash',
      });
    }
    if (path === '/runners' && method === 'GET') return this.json(route, this.runners);
    if (path === '/runs' && method === 'GET') return this.json(route, this.runs);
    if (path === '/runs' && method === 'POST') {
      const run = { id: 'run1', planId: 'p1', runnerId: null, status: 'DONE', users: 50, rampUpSeconds: 60, holdSeconds: 300, stopReason: null, createdAt: '2027-01-10T10:00:00Z', startedAt: '2027-01-10T10:00:05Z', endedAt: '2027-01-10T10:06:05Z' };
      this.runs = [run];
      return this.json(route, run, 201);
    }
    if (path === '/runs/run1') return this.json(route, this.runs[0]);
    if (path === '/runs/run1/metrics') {
      return this.json(route, Array.from({ length: 60 }, (_, i) => ({
        epochSecond: 1000 + i, label: 'ALL', samples: 40 + i * 3, errors: i % 17 === 0 ? 2 : 0,
        p50Ms: 45 + Math.round(Math.sin(i / 6) * 6), p90Ms: 90, p95Ms: 100 + i + Math.round(Math.sin(i / 4) * 12),
        p99Ms: 150 + i * 2 + Math.round(Math.cos(i / 5) * 20), maxMs: 260 + i, bytes: 0 })));
    }
    if (path === '/runs/run1/report' && method === 'GET') return this.json(route, {}, 404);
    if (path === '/runs/run1/report' && method === 'POST') {
      return this.json(route, {
        id: 'rep1', model: 'gemini-2.5-flash', createdAt: '2027-01-10T10:07:00Z',
        facts: JSON.stringify({ analysis: { totals: { samples: 1635, errorPercent: 0, p95Ms: 115 }, labels: [] }, criteria: [] }),
        markdown: '## Summary\n\nThe API held up at 50 users.\n\n## What slowed down\n\nResponse times rose steadily once more than 40 users were active, mostly on the product list.\n\n## What to try next\n\n- Cache the product list for a few seconds.\n- Run again at 100 users to find where errors start.',
      });
    }
    return this.json(route, { detail: `no fake for ${method} ${path}` }, 404);
  }
}

function safeJson(text: string): unknown {
  try {
    return JSON.parse(text);
  } catch {
    return text;
  }
}
