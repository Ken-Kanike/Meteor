import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { WritableSignal, signal } from '@angular/core';
import { KeyVault } from '../../core/key-vault.service';
import { PlansPage } from './plans.page';

describe('PlansPage', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [PlansPage],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        // An unlocked key in this browser, as the vault would hold after the passphrase is entered.
        {
          provide: KeyVault,
          useValue: {
            ready: signal(true),
            hasKeys: signal(true),
            state: signal('unlocked'),
            keys: () => ({ groq: 'k' }),
          },
        },
      ],
    });
    http = TestBed.inject(HttpTestingController);
  });

  type Page = {
    spec: string;
    users: number;
    planJson: WritableSignal<string>;
    tab: WritableSignal<number>;
    draftPlan(): void;
    save(): void;
  };

  it('drafts a plan with AI, shows the notes and puts the plan in the editor', () => {
    const fixture = TestBed.createComponent(PlansPage);
    http.expectOne('/api/v1/plans').flush([]);
    http
      .expectOne('/api/v1/ai/status')
      .flush({ available: true, remainingToday: 20, providers: {} });
    const page = fixture.componentInstance as unknown as Page;
    page.spec = 'openapi: 3.0.0';
    page.users = 80;
    page.draftPlan();

    const req = http.expectOne('/api/v1/ai/plan-drafts');
    expect(req.request.body.users).toBe(80);
    req.flush({
      plan: '{"name":"Drafted"}',
      notes: ['Prove you own shop.example.com before running this plan.'],
      provider: 'gemini',
      model: 'm',
    });
    http
      .expectOne('/api/v1/ai/status')
      .flush({ available: true, remainingToday: 19, providers: {} });
    fixture.detectChanges();

    expect(page.planJson()).toContain('"Drafted"');
    expect(fixture.nativeElement.textContent).toContain('Prove you own shop.example.com');
    expect(fixture.nativeElement.textContent).toContain('19 AI requests left');
  });

  it('refuses to save JSON that does not parse and opens a saved plan', () => {
    const fixture = TestBed.createComponent(PlansPage);
    http.expectOne('/api/v1/plans').flush([]);
    http
      .expectOne('/api/v1/ai/status')
      .flush({ available: false, remainingToday: 0, providers: {} });
    const page = fixture.componentInstance as unknown as Page;
    const router = TestBed.inject(Router);
    const navigate = vi.spyOn(router, 'navigate').mockResolvedValue(true);

    page.tab.set(2);
    page.planJson.set('{ not json');
    page.save();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('not valid JSON');
    http.expectNone('/api/v1/plans');

    page.planJson.set('{"name": "ok"}');
    page.save();
    http.expectOne((r) => r.method === 'POST' && r.url === '/api/v1/plans').flush({ id: 'p1' });
    expect(navigate).toHaveBeenCalledWith(['/plans', 'p1']);
  });
});
