import { TestBed } from '@angular/core/testing';
import { ServerWake } from './server-wake';

describe('ServerWake', () => {
  beforeEach(() => vi.useFakeTimers());
  afterEach(() => vi.useRealTimers());

  it('speaks up only for slow calls, and stops when the last one ends', () => {
    const wake = TestBed.inject(ServerWake);
    const quick = wake.track();
    quick();
    vi.advanceTimersByTime(10_000);
    expect(wake.waking()).toBe(false);

    const [a, b] = [wake.track(), wake.track()];
    vi.advanceTimersByTime(4000);
    expect(wake.waking()).toBe(true);
    a();
    expect(wake.waking()).toBe(true);
    b();
    expect(wake.waking()).toBe(false);
  });
});
