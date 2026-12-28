import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { HostsPage } from './hosts.page';

describe('HostsPage', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [HostsPage],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
  });

  it('shows the proof to add and reports when it is found', () => {
    const fixture = TestBed.createComponent(HostsPage);
    http.expectOne('/api/v1/targets').flush([]);
    const page = fixture.componentInstance as unknown as { host: string; start(): void };
    page.host = 'api.example.com';
    page.start();

    const req = http.expectOne('/api/v1/targets');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ host: 'api.example.com', method: 'DNS' });
    const target = { id: 't1', host: 'api.example.com', method: 'DNS', status: 'PENDING' };
    req.flush({ target, challenge: 'meteor-verify=abc', instructions: 'Add a TXT record at _meteor-challenge.api.example.com' });
    http.expectOne('/api/v1/targets').flush([target]);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('meteor-verify=abc');

    (fixture.componentInstance as unknown as { check(t: unknown): void }).check(target);
    http.expectOne('/api/v1/targets/t1/verify').flush({ ...target, status: 'VERIFIED' });
    http.expectOne('/api/v1/targets').flush([{ ...target, status: 'VERIFIED' }]);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('api.example.com is verified');
    expect(fixture.nativeElement.textContent).not.toContain('meteor-verify=abc');
  });
});
