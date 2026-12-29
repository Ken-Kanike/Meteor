import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { AuthService, Person } from './auth.service';
import { KeyVault } from './key-vault.service';

describe('KeyVault', () => {
  const person = signal<Person | null>({
    id: 'user_vault',
    name: 'Ada',
    email: null,
    imageUrl: null,
  });

  function vault(): KeyVault {
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({ providers: [{ provide: AuthService, useValue: { person } }] });
    const v = TestBed.inject(KeyVault);
    TestBed.tick();
    return v;
  }

  beforeEach(() => localStorage.clear());

  it('keeps keys sealed in this browser and opens them only with the passphrase', async () => {
    const first = vault();
    expect(first.state()).toBe('none');
    await first.create('correct horse battery');
    await first.save('groq', 'gsk_plain_key_value_0001');

    const stored = localStorage.getItem('meteor-ai-keys.user_vault') ?? '';
    expect(stored).not.toContain('gsk_plain_key_value_0001');
    expect(first.keys()).toEqual({ groq: 'gsk_plain_key_value_0001' });

    const later = vault();
    expect(later.state()).toBe('locked');
    expect(later.hasKeys()).toBe(true);
    expect(later.keys()).toEqual({});
    await expect(later.unlock('wrong passphrase')).rejects.toThrow('not right');
    await later.unlock('correct horse battery');
    expect(later.keys()).toEqual({ groq: 'gsk_plain_key_value_0001' });

    later.lock();
    expect(later.ready()).toBe(false);
  });

  it('removes one key, or everything after a forgotten passphrase', async () => {
    const v = vault();
    await v.create('another passphrase');
    await v.save('gemini', 'AIza_plain_key_value_0001');
    await v.save('groq', 'gsk_plain_key_value_0002');
    await v.remove('gemini');
    expect(Object.keys(v.saved())).toEqual(['groq']);

    v.forget();
    expect(v.state()).toBe('none');
    expect(localStorage.getItem('meteor-ai-keys.user_vault')).toBeNull();
  });

  it('tries the chosen provider first, and falls back when its key is removed', async () => {
    const v = vault();
    expect(v.first()).toBeNull();
    await v.create('another passphrase');
    await v.save('openai', 'sk-plain_key_value_0001');
    await v.save('groq', 'gsk_plain_key_value_0002');
    expect(v.first()).toBe('groq');

    v.useFirst('openai');
    expect(vault().first()).toBe('openai');
    await v.save('gemini', 'AIza_plain_key_value_0003');
    expect(v.first()).toBe('openai');
    await v.remove('openai');
    expect(v.first()).toBe('gemini');
  });
});
