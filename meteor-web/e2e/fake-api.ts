import { Page, Route } from '@playwright/test';

/** A small in-memory stand-in for the Meteor api, enough to click through the app. */
export class FakeApi {
  signedIn = true;
  targets: Record<string, unknown>[] = [];
  plans: Record<string, unknown>[] = [];
  runs: Record<string, unknown>[] = [];
  runners: Record<string, unknown>[] = [{ id: 'r1', name: 'Laptop', version: '0.1.0', lastSeenAt: null, active: true }];
  requests: { method: string; path: string; body: unknown }[] = [];

  async install(page: Page): Promise<void> {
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

    if (path === '/me') {
      return this.signedIn ? this.json(route, { id: 'u1', login: 'octo', displayName: null }) : this.json(route, {}, 401);
    }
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
      return this.json(route, Array.from({ length: 30 }, (_, i) => ({ epochSecond: 1000 + i, label: 'ALL', samples: 40 + i, errors: 0, p50Ms: 50, p90Ms: 90, p95Ms: 100 + i, p99Ms: 150 + i, maxMs: 200 + i, bytes: 0 })));
    }
    if (path === '/runs/run1/report' && method === 'GET') return this.json(route, {}, 404);
    if (path === '/runs/run1/report' && method === 'POST') {
      return this.json(route, {
        id: 'rep1', model: 'gemini-2.5-flash', createdAt: '2027-01-10T10:07:00Z',
        facts: JSON.stringify({ analysis: { totals: { samples: 1635, errorPercent: 0, p95Ms: 115 }, labels: [] }, criteria: [] }),
        markdown: '## Summary\n\nThe API held up at 50 users.',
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
