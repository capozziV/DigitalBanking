import { randomBytes } from 'node:crypto';
import { Inject, Injectable } from '@nestjs/common';
import { KEY_VALUE_STORE, type KeyValueStore } from '../redis/key-value-store.js';

export const RECIPIENT_TOKEN_TTL_SECONDS = 600;
const PREFIX = 'bff:recipient:';

interface Stored {
  accountId: string;
  recipientName: string;
  sessionId: string;
  /** The recipient's customer, kept only to save a contact after the transfer; never sent to the browser. */
  recipientCustomerId?: string;
  /** How the recipient was found: only a phone typed by the customer may become a contact. */
  origin?: RecipientOrigin;
}

export type RecipientOrigin = 'phone' | 'suggestion';

export interface ResolvedRecipient {
  accountId: string;
  recipientCustomerId: string | null;
  origin: RecipientOrigin;
}

/**
 * The browser never sees the destination account id: it gets an opaque random token, and the BFF keeps
 * the account behind it in Redis for ten minutes, bound to the session. The token is not consumed on use,
 * so a repeated request with the same Idempotency-Key still works.
 */
@Injectable()
export class RecipientTokenService {
  constructor(@Inject(KEY_VALUE_STORE) private readonly store: KeyValueStore) {}

  async issue(
    accountId: string,
    recipientName: string,
    sessionId: string,
    recipientCustomerId?: string,
    origin: RecipientOrigin = 'suggestion',
  ): Promise<string> {
    const token = randomBytes(32).toString('base64url');
    const stored: Stored = { accountId, recipientName, sessionId, recipientCustomerId, origin };
    await this.store.set(PREFIX + token, JSON.stringify(stored), RECIPIENT_TOKEN_TTL_SECONDS);
    return token;
  }

  /** The account id, or null when the token is unknown, expired or of another session. */
  async resolve(token: unknown, sessionId: string): Promise<string | null> {
    return (await this.resolveRecipient(token, sessionId))?.accountId ?? null;
  }

  /** The account and, when known, the customer behind the token; null when it is unknown, expired or of another session. */
  async resolveRecipient(token: unknown, sessionId: string): Promise<ResolvedRecipient | null> {
    if (typeof token !== 'string' || token === '') return null;
    const raw = await this.store.get(PREFIX + token);
    if (raw === null) return null;
    try {
      const stored = JSON.parse(raw) as Partial<Stored>;
      if (typeof stored.accountId !== 'string' || stored.sessionId !== sessionId) return null;
      return {
        accountId: stored.accountId,
        recipientCustomerId:
          typeof stored.recipientCustomerId === 'string' ? stored.recipientCustomerId : null,
        // A token without a known origin is treated as the restrictive one.
        origin: stored.origin === 'phone' ? 'phone' : 'suggestion',
      };
    } catch {
      return null;
    }
  }
}
