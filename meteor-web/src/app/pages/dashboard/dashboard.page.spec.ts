import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { DashboardPage } from './dashboard.page';

describe('DashboardPage', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [DashboardPage],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
  });

  function load(fixture: ReturnType<typeof TestBed.createComponent<DashboardPage>>) {
    http.expectOne('/api/v1/targets').flush([{ id: 't', host: 'shop.example.com', method: 'DNS', status: 'VERIFIED' }]);
    http.expectOne('/api/v1/plans').flush([]);
    http.expectOne('/api/v1/runs').flush([]);
    http.expectOne('/api/v1/runners').flush([]);
    fixture.detectChanges();
  }

  it('shows counts and the getting-started list for a new user', () => {
    const fixture = TestBed.createComponent(DashboardPage);
    load(fixture);
    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('1 verified hosts');
    expect(text).toContain('Getting started');
    expect(text).toContain('No runs yet.');
  });

  it('shows the runner command once after pairing', () => {
    const fixture = TestBed.createComponent(DashboardPage);
    load(fixture);
    fixture.componentInstance.pair();
    http.expectOne('/api/v1/runners').flush({ runner: { id: 'r', name: 'My laptop', active: true }, token: 'mtr_example' });
    http.expectOne('/api/v1/targets').flush([]);
    http.expectOne('/api/v1/plans').flush([]);
    http.expectOne('/api/v1/runs').flush([]);
    http.expectOne('/api/v1/runners').flush([{ id: 'r', name: 'My laptop', active: true, lastSeenAt: null }]);
    fixture.detectChanges();
    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('METEOR_RUNNER_TOKEN=mtr_example');
    expect(text).toContain('shown only once');
  });
});
