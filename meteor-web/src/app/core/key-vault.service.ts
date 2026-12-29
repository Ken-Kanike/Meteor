import { Injectable, computed, effect, inject, signal } from '@angular/core';
import { AI_PROVIDERS, AiProviderName } from './ai-providers';
import { AuthService } from './auth.service';

export type VaultState = 'none' | 'locked' | 'unlocked';

/** What this browser keeps: the keys sealed under the passphrase, and which providers have one. */
interface StoredVault {
  v: 1;
  salt: string;
  iv: string;
  data: string;
  saved: Partial<Record<AiProviderName, string>>;
  /** The provider to try first, when the person chose one. */
  first?: AiProviderName;
}

type Keys = Partial<Record<AiProviderName, string>>;

/** PBKDF2 rounds; OWASP's 2023 advice for PBKDF2-HMAC-SHA256. */
const ROUNDS = 600_000;
const STORE_PREFIX = 'meteor-ai-keys.';

const toB64 = (bytes: Uint8Array) => btoa(String.fromCharCode(...bytes));
const fromB64 = (text: string) => Uint8Array.from(atob(text), (c) => c.charCodeAt(0));

/**
 * Keeps each person's AI keys in this browser only. The keys are sealed with AES-256-GCM under a key
 * derived from their passphrase with PBKDF2, and stored in local storage. Meteor's server never stores them: once
 * unlocked for this tab, the keys are sent with AI requests only, and forgotten when the tab closes or is locked.
 */
@Injectable({ providedIn: 'root' })
export class KeyVault {
  private readonly auth = inject(AuthService);
  private readonly record = signal<StoredVault | null>(null);
  private readonly open = signal<Keys | null>(null);
  private cryptoKey: CryptoKey | null = null;
  private userId: string | null = null;

  readonly state = computed<VaultState>(() =>
    !this.record() ? 'none' : this.open() ? 'unlocked' : 'locked',
  );
  /** When each provider's key was saved; readable while locked, because it holds no key. */
  readonly saved = computed(() => this.record()?.saved ?? {});
  readonly hasKeys = computed(() => Object.keys(this.saved()).length > 0);
  /** The provider tried first: the person's choice while its key is saved, or the first saved one in Meteor's order. */
  readonly first = computed<AiProviderName | null>(() => {
    const saved = this.saved();
    const chosen = this.record()?.first;
    return chosen && saved[chosen] ? chosen : (AI_PROVIDERS.find((p) => saved[p.name])?.name ?? null);
  });
  /** True when AI requests can carry a key right now. */
  readonly ready = computed(() => !!this.open() && Object.keys(this.open()!).length > 0);

  constructor() {
    effect(() => this.switchUser(this.auth.person()?.id ?? null));
  }

  /** The unlocked keys, for the api client to send with an AI request. */
  keys(): Keys {
    return this.open() ?? {};
  }

  /** Makes a new, empty vault under a passphrase, unlocked. */
  async create(passphrase: string): Promise<void> {
    const salt = crypto.getRandomValues(new Uint8Array(16));
    this.cryptoKey = await derive(passphrase, salt);
    await this.write({}, salt, {});
  }

  /** Opens the vault; throws when the passphrase is wrong. */
  async unlock(passphrase: string): Promise<void> {
    const stored = this.record();
    if (!stored) {
      throw new Error('no keys are saved in this browser');
    }
    const key = await derive(passphrase, fromB64(stored.salt));
    let plain: ArrayBuffer;
    try {
      plain = await crypto.subtle.decrypt(
        { name: 'AES-GCM', iv: fromB64(stored.iv) },
        key,
        fromB64(stored.data),
      );
    } catch {
      throw new Error('That passphrase is not right.');
    }
    this.cryptoKey = key;
    this.open.set(JSON.parse(new TextDecoder().decode(plain)) as Keys);
  }

  lock(): void {
    this.cryptoKey = null;
    this.open.set(null);
  }

  async save(provider: AiProviderName, apiKey: string): Promise<void> {
    const keys = { ...this.requireOpen(), [provider]: apiKey.trim() };
    const saved = { ...this.saved(), [provider]: new Date().toISOString() };
    await this.write(keys, fromB64(this.record()!.salt), saved);
  }

  async remove(provider: AiProviderName): Promise<void> {
    const keys = { ...this.requireOpen() };
    delete keys[provider];
    const saved = { ...this.saved() };
    delete saved[provider];
    await this.write(keys, fromB64(this.record()!.salt), saved);
  }

  /** Remembers which provider to try first. No key changes, so this works while locked too. */
  useFirst(provider: AiProviderName): void {
    const record = this.record();
    if (record && this.userId) {
      this.keep({ ...record, first: provider });
    }
  }

  /** Removes every saved key and the passphrase from this browser, such as after a forgotten passphrase. */
  forget(): void {
    if (this.userId) {
      localStorage.removeItem(STORE_PREFIX + this.userId);
    }
    this.lock();
    this.record.set(null);
  }

  private requireOpen(): Keys {
    const keys = this.open();
    if (!keys || !this.cryptoKey || !this.record()) {
      throw new Error('Unlock your keys first.');
    }
    return keys;
  }

  private async write(keys: Keys, salt: Uint8Array, saved: StoredVault['saved']): Promise<void> {
    if (!this.cryptoKey || !this.userId) {
      throw new Error('Sign in and unlock your keys first.');
    }
    const iv = crypto.getRandomValues(new Uint8Array(12));
    const sealed = await crypto.subtle.encrypt(
      { name: 'AES-GCM', iv },
      this.cryptoKey,
      new TextEncoder().encode(JSON.stringify(keys)),
    );
    const record: StoredVault = {
      v: 1,
      salt: toB64(salt),
      iv: toB64(iv),
      data: toB64(new Uint8Array(sealed)),
      saved,
      first: this.record()?.first,
    };
    this.keep(record);
    this.open.set(keys);
  }

  private keep(record: StoredVault): void {
    localStorage.setItem(STORE_PREFIX + this.userId, JSON.stringify(record));
    this.record.set(record);
  }

  private switchUser(id: string | null): void {
    if (id === this.userId) {
      return;
    }
    this.userId = id;
    this.lock();
    let stored: StoredVault | null = null;
    if (id) {
      try {
        const parsed = JSON.parse(
          localStorage.getItem(STORE_PREFIX + id) ?? 'null',
        ) as StoredVault | null;
        stored = parsed?.v === 1 ? parsed : null;
      } catch {
        stored = null;
      }
    }
    this.record.set(stored);
  }
}

async function derive(passphrase: string, salt: Uint8Array): Promise<CryptoKey> {
  const material = await crypto.subtle.importKey(
    'raw',
    new TextEncoder().encode(passphrase),
    'PBKDF2',
    false,
    ['deriveKey'],
  );
  return crypto.subtle.deriveKey(
    { name: 'PBKDF2', salt: salt as BufferSource, iterations: ROUNDS, hash: 'SHA-256' },
    material,
    { name: 'AES-GCM', length: 256 },
    false,
    ['encrypt', 'decrypt'],
  );
}
