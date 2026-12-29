import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RunReportPage } from './run-report.page';

describe('RunReportPage', () => {
  it('writes the report when none exists and strips unsafe HTML from it', async () => {
    TestBed.configureTestingModule({
      imports: [RunReportPage],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(RunReportPage);
    fixture.componentRef.setInput('id', 'r1');
    fixture.detectChanges();

    http.expectOne((r) => r.method === 'GET' && r.url === '/api/v1/runs/r1/report').flush(null, { status: 404, statusText: 'Not Found' });
    const facts = {
      analysis: { totals: { samples: 1200, errorPercent: 0.5, p95Ms: 210 }, labels: [{ label: 'Home', samples: 1200, errorPercent: 0.5, p95Ms: 210 }] },
      criteria: [{ metric: 'P95_MS', max: 800, actual: 210, passed: true }],
    };
    http.expectOne((r) => r.method === 'POST' && r.url === '/api/v1/runs/r1/report').flush({
      id: 'rep', model: 'gemini-3.8-flash', createdAt: '2027-01-10T10:00:00Z', facts: JSON.stringify(facts),
      markdown: '## Summary\n\nHeld up well.<script>alert(1)</script><img src=x onerror=alert(1)>',
    });
    fixture.detectChanges();
    await fixture.whenStable();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('Held up well.');
    expect(el.textContent).toContain('1200');
    expect(el.textContent).toContain('P95_MS at most 800: met');
    expect(el.querySelector('script')).toBeNull();
    expect(el.querySelector('img')?.getAttribute('onerror')).toBeNull();
  });
});
