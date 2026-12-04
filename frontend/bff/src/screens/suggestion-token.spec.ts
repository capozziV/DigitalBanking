import { InMemoryKeyValueStore } from '../testing/in-memory-key-value-store.js';
import { SUGGESTION_TOKEN_TTL_SECONDS, SuggestionTokenService } from './suggestion-token.js';

const CUSTOMER = '9c1d4a52-3b7e-4e0f-8a31-6d2f5b8e7c90';

describe('SuggestionTokenService', () => {
  let now: number;
  let store: InMemoryKeyValueStore;
  let service: SuggestionTokenService;

  beforeEach(() => {
    now = 1_000_000;
    store = new InMemoryKeyValueStore(() => now);
    service = new SuggestionTokenService(store);
  });

  describe('intentRef', () => {
    const OTHER = '11111111-1111-4111-8111-111111111111';

    it('is stable for the same user and recipient, whatever the session or the load', async () => {
      const first = await service.intentRef('ana@example.test', CUSTOMER);
      expect(await service.intentRef('ana@example.test', CUSTOMER)).toBe(first);
      expect(await new SuggestionTokenService(store).intentRef('ana@example.test', CUSTOMER)).toBe(
        first,
      );
    });

    it('differs per user and per recipient', async () => {
      const base = await service.intentRef('ana@example.test', CUSTOMER);
      expect(await service.intentRef('bia@example.test', CUSTOMER)).not.toBe(base);
      expect(await service.intentRef('ana@example.test', OTHER)).not.toBe(base);
    });

    it('does not expose the customer or the email', async () => {
      const ref = await service.intentRef('ana@example.test', CUSTOMER);
      expect(ref).not.toContain(CUSTOMER);
      expect(ref).not.toContain('ana');
      expect(ref).toMatch(/^[A-Za-z0-9_-]+$/);
    });
  });

  it('round-trips the customer, with the name, for the same session', async () => {
    const ref = await service.issue(CUSTOMER, 'Bruno Lima', 'session-1');
    expect(await service.resolve(ref, 'session-1')).toEqual({
      customerId: CUSTOMER,
      name: 'Bruno Lima',
    });
  });

  it('is opaque and random, and lives under bff:suggestion:{ref}', async () => {
    const first = await service.issue(CUSTOMER, 'Bruno Lima', 'session-1');
    const second = await service.issue(CUSTOMER, 'Bruno Lima', 'session-1');
    expect(first).not.toBe(second);
    expect(first).not.toContain(CUSTOMER);
    expect(Buffer.from(first, 'base64url').toString()).not.toContain(CUSTOMER);
    expect(store.keys()).toContain(`bff:suggestion:${first}`);
  });

  it('refuses a ref of another session, an expired one and garbage', async () => {
    const ref = await service.issue(CUSTOMER, 'Bruno Lima', 'session-1');
    expect(await service.resolve(ref, 'session-2')).toBeNull();
    for (const garbage of [undefined, null, 42, '', {}]) {
      expect(await service.resolve(garbage, 'session-1')).toBeNull();
    }
    now += SUGGESTION_TOKEN_TTL_SECONDS * 1000 + 1;
    expect(await service.resolve(ref, 'session-1')).toBeNull();
  });

  it('lives for ten minutes', () => {
    expect(SUGGESTION_TOKEN_TTL_SECONDS).toBe(600);
  });
});
