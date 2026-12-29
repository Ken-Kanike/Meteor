import { responseMs } from './knee';

describe('landing page demo', () => {
  it('stays flat, then climbs once the example API is full', () => {
    expect(responseMs(50)).toBeLessThan(95);
    expect(responseMs(200)).toBeLessThan(120);
    expect(responseMs(400)).toBeGreaterThan(400);
    for (let u = 2; u <= 500; u++) {
      expect(responseMs(u)).toBeGreaterThanOrEqual(responseMs(u - 1) - 1e-6);
    }
  });
});
