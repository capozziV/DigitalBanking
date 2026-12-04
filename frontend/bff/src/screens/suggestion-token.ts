import { createHmac, randomBytes } from 'node:crypto';
import { Inject, Injectable } from '@nestjs/common';
import { KEY_VALUE_STORE, type KeyValueStore } from '../redis/key-value-store.js';

export const SUGGESTION_TOKEN_TTL_SECONDS = 600;
const PREFIX = 'bff:suggestion:';
const INTENT_KEY = 'bff:intent-ref-key';

interface Stored {
  customerId: string;
  name: string;
  sessionId: string;
}

export interface ResolvedSuggestion {
  customerId: string;
  name: string;
}

/**
 * A suggestion reaches the browser as a name and an opaque `ref`: the customer behind it stays in Redis for ten
 * minutes, bound to the session. Like the recipient token, the ref is not consumed on use.
 */
@Injectable()
export class SuggestionTokenService {
  constructor(@Inject(KEY_VALUE_STORE) private readonly store: KeyValueStore) {}

  async issue(customerId: string, name: string, sessionId: string): Promise<string> {
    const ref = randomBytes(32).toString('base64url');
    const stored: Stored = { customerId, name, sessionId };
    await this.store.set(PREFIX + ref, JSON.stringify(stored), SUGGESTION_TOKEN_TTL_SECONDS);
    return ref;
  }

  /**
   * A stable, opaque handle of "this user paying this customer", unlike the ref, which changes on every load. The web
   * uses it as the intention of the Idempotency-Key, so a retry after a lost answer reuses the key. It is an HMAC with
   * a key shared through Redis, so it cannot be reversed to the customer or the email.
   */
  async intentRef(email: string, customerId: string): Promise<string> {
    const key = await this.intentKey();
    return createHmac('sha256', key).update(`${email}\n${customerId}`).digest('base64url');
  }

  private async intentKey(): Promise<Buffer> {
    await this.store.setIfAbsent(INTENT_KEY, randomBytes(32).toString('base64url'));
    const stored = await this.store.get(INTENT_KEY);
    if (stored === null) throw new Error('intent key vanished');
    return Buffer.from(stored, 'base64url');
  }

  /** The customer behind the ref, or null when it is unknown, expired or of another session. */
  async resolve(ref: unknown, sessionId: string): Promise<ResolvedSuggestion | null> {
    if (typeof ref !== 'string' || ref === '') return null;
    const raw = await this.store.get(PREFIX + ref);
    if (raw === null) return null;
    try {
      const stored = JSON.parse(raw) as Partial<Stored>;
      if (
        typeof stored.customerId !== 'string' ||
        typeof stored.name !== 'string' ||
        stored.sessionId !== sessionId
      ) {
        return null;
      }
      return { customerId: stored.customerId, name: stored.name };
    } catch {
      return null;
    }
  }
}
