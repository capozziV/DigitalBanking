import { randomBytes } from 'node:crypto';
import { Inject, Injectable } from '@nestjs/common';
import { KEY_VALUE_STORE, type KeyValueStore } from '../redis/key-value-store.js';

export const SUGGESTION_TOKEN_TTL_SECONDS = 600;
const PREFIX = 'bff:suggestion:';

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
