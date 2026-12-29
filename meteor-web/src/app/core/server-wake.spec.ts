import { TestBed } from '@angular/core/testing';
import { ServerWake } from './server-wake';

describe('ServerWake', () => {
  beforeEach(() => vi.useFakeTimers());
  afterEach(() => vi.useRealTimers());

  it('speaks up only for slow calls, and stops when the last one ends', () => {
    const wake = TestBed.inject(ServerWake);
    const [a, b] = [wake.track(), wake.track()];
    vi.advanceTimersByTime(4000);
    expect(wake.waking()).toBe(true);
    a();
    expect(wake.waking()).toBe(true);
    b();
    expect(wake.waking()).toBe(false);
  });

  it('stays quiet about a slow call when the server has just answered another', () => {
    const wake = TestBed.inject(ServerWake);
    wake.track()();
    const slow = wake.track();
    vi.advanceTimersByTime(9000);
    expect(wake.waking()).toBe(false);
    slow();

    vi.advanceTimersByTime(20 * 60_000);
    wake.track();
    vi.advanceTimersByTime(4000);
    expect(wake.waking()).toBe(true);
  });
});
