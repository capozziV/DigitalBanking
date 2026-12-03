import { InMemoryKeyValueStore } from '../testing/in-memory-key-value-store.js';
import { RECIPIENT_TOKEN_TTL_SECONDS, RecipientTokenService } from './recipient-token.js';

const ACCOUNT = '0b6f3f0e-1c53-4f6d-9a77-2f0a9a3f1a10';

describe('RecipientTokenService', () => {
  let now: number;
  let store: InMemoryKeyValueStore;
  let service: RecipientTokenService;

  beforeEach(() => {
    now = 1_000_000;
    store = new InMemoryKeyValueStore(() => now);
    service = new RecipientTokenService(store);
  });

  it('round-trips the account for the same session', async () => {
    const token = await service.issue(ACCOUNT, 'Bruno Lima', 'session-1');
    expect(await service.resolve(token, 'session-1')).toBe(ACCOUNT);
  });

  it('is opaque: random, and does not carry the account id', async () => {
    const first = await service.issue(ACCOUNT, 'Bruno Lima', 'session-1');
    const second = await service.issue(ACCOUNT, 'Bruno Lima', 'session-1');
    expect(first).not.toBe(second);
    expect(first).not.toContain(ACCOUNT);
    expect(Buffer.from(first, 'base64url').toString()).not.toContain(ACCOUNT);
  });

  it('keeps the entry under bff:recipient:{token}', async () => {
    const token = await service.issue(ACCOUNT, 'Bruno Lima', 'session-1');
    expect(store.keys()).toEqual([`bff:recipient:${token}`]);
  });

  it('refuses an unknown token', async () => {
    expect(await service.resolve('does-not-exist', 'session-1')).toBeNull();
  });

  it('refuses a token issued to another session', async () => {
    const token = await service.issue(ACCOUNT, 'Bruno Lima', 'session-1');
    expect(await service.resolve(token, 'session-2')).toBeNull();
  });

  it('refuses an expired token', async () => {
    const token = await service.issue(ACCOUNT, 'Bruno Lima', 'session-1');
    now += RECIPIENT_TOKEN_TTL_SECONDS * 1000 + 1;
    expect(await service.resolve(token, 'session-1')).toBeNull();
  });

  it('does not consume the token: resolves again', async () => {
    const token = await service.issue(ACCOUNT, 'Bruno Lima', 'session-1');
    await service.resolve(token, 'session-1');
    expect(await service.resolve(token, 'session-1')).toBe(ACCOUNT);
  });

  it.each([undefined, null, 42, '', {}])('refuses the garbage %j', async (token) => {
    expect(await service.resolve(token, 'session-1')).toBeNull();
  });

  it('keeps the recipient customer behind the token, never in it', async () => {
    const customer = '9c1d4a52-3b7e-4e0f-8a31-6d2f5b8e7c90';
    const token = await service.issue(ACCOUNT, 'Bruno Lima', 'session-1', customer, 'phone');
    expect(await service.resolveRecipient(token, 'session-1')).toEqual({
      accountId: ACCOUNT,
      recipientCustomerId: customer,
      origin: 'phone',
    });
    expect(Buffer.from(token, 'base64url').toString()).not.toContain(customer);
    expect(await service.resolveRecipient(token, 'session-2')).toBeNull();
  });

  it('treats a legacy token without origin as a suggestion, so it can never save a contact', async () => {
    const customer = '9c1d4a52-3b7e-4e0f-8a31-6d2f5b8e7c90';
    await store.set(
      'bff:recipient:legacy-token',
      JSON.stringify({
        accountId: ACCOUNT,
        recipientName: 'Bruno Lima',
        sessionId: 'session-1',
        recipientCustomerId: customer,
      }),
      RECIPIENT_TOKEN_TTL_SECONDS,
    );
    expect(await service.resolveRecipient('legacy-token', 'session-1')).toEqual({
      accountId: ACCOUNT,
      recipientCustomerId: customer,
      origin: 'suggestion',
    });
  });

  it('resolves without a customer when the token was issued without one', async () => {
    const token = await service.issue(ACCOUNT, 'Bruno Lima', 'session-1');
    expect(await service.resolveRecipient(token, 'session-1')).toEqual({
      accountId: ACCOUNT,
      recipientCustomerId: null,
      origin: 'suggestion',
    });
  });
});
