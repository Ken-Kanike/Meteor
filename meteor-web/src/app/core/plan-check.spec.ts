import { checkPlan } from './plan-check';

const plan = (users: number, hold = 60) =>
  JSON.stringify({
    load: { users, rampUpSeconds: 10, holdSeconds: hold },
    scenarios: [
      { steps: [{ url: 'https://a.example.com/x' }, { url: 'https://a.example.com/y' }] },
    ],
  });

describe('checkPlan', () => {
  it('sums up a plan that is fine', () => {
    const check = checkPlan(plan(50));
    expect(check).toMatchObject({
      error: null,
      warnings: [],
      hosts: ['a.example.com'],
      requests: 2,
    });
    expect(check.load?.users).toBe(50);
  });

  it('warns before saving a plan the api would refuse to run', () => {
    expect(checkPlan(plan(5000)).warnings[0]).toContain('at most 500 users');
    expect(checkPlan(plan(5, 1800)).warnings[0]).toContain('30 minutes');
  });

  it('explains text that is not JSON', () => {
    expect(checkPlan('{ nope').error).toContain('not valid JSON');
    expect(checkPlan('null').error).toBeNull();
  });
});
