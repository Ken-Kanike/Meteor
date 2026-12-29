import { frontendApiHost } from './clerk';

describe('frontendApiHost', () => {
  const key = (host: string, kind = 'test') => `pk_${kind}_${btoa(host + '$')}`;

  it('reads the Frontend API host from a publishable key', () => {
    expect(frontendApiHost(key('happy-cat-12.clerk.accounts.dev'))).toBe('happy-cat-12.clerk.accounts.dev');
    expect(frontendApiHost(key('clerk.example.com', 'live'))).toBe('clerk.example.com');
  });

  it('refuses anything that could point a script tag elsewhere', () => {
    expect(frontendApiHost('')).toBeNull();
    expect(frontendApiHost('sk_test_abc')).toBeNull();
    expect(frontendApiHost(`pk_test_${btoa('evil.example.com/x?$')}`)).toBeNull();
    expect(frontendApiHost(`pk_test_${btoa('no-dollar.clerk.accounts.dev')}`)).toBeNull();
    expect(frontendApiHost('pk_test_%%%')).toBeNull();
  });
});
