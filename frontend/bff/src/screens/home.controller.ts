import { BadRequestException, Controller, Get, Query, UseGuards } from '@nestjs/common';
import { BackendClient } from '../backend/backend-client.js';
import { CurrentSession, SessionGuard } from '../session/session.guard.js';
import type { Session } from '../session/session.service.js';
import { SuggestionTokenService } from './suggestion-token.js';
import type { ContactSuggestionDTO } from './contacts.js';
import { orNull, toAccountView, toEntryView, type AccountDTO, type StatementDTO } from './views.js';

const LATEST_ENTRIES = 5;
const MAX_CURSOR_LENGTH = 1024;
/**
 * The statement is a projection fed by events: right after the account opens it may not know it yet (404). That is an
 * empty statement, not a missing account.
 */
const EMPTY_STATEMENT: StatementDTO = { entries: [], nextCursor: null };

interface DailyLimitDTO {
  limitCents: number;
  usedCents: number;
  availableCents: number;
}

/** "Início" and "Extrato": the screens that read the account, the daily limit and the statement. */
@Controller()
@UseGuards(SessionGuard)
export class HomeController {
  constructor(
    private readonly backend: BackendClient,
    private readonly suggestionTokens: SuggestionTokenService,
  ) {}

  @Get('home')
  async home(@CurrentSession() session: Session) {
    const options = { token: session.accessToken };
    const account = await this.backend.get<AccountDTO>('accounts', '/accounts/me', options);
    // Statement default page (the cached one); the screen shows its first entries.
    const [limit, statement, suggestions] = await Promise.all([
      this.backend.get<DailyLimitDTO>('transfers', `/accounts/${account.id}/daily-limit`, options),
      orNull(
        this.backend.get<StatementDTO>('statement', `/accounts/${account.id}/statement`, options),
      ),
      this.suggestionsOf(session),
    ]);
    return {
      account: toAccountView(account),
      dailyLimit: {
        limit: limit.limitCents,
        used: limit.usedCents,
        available: limit.availableCents,
      },
      latestEntries: (statement ?? EMPTY_STATEMENT).entries
        .slice(0, LATEST_ENTRIES)
        .map(toEntryView),
      suggestions,
    };
  }

  /**
   * Who the customer paid or was paid by lately: a name and an opaque ref (the customer stays in Redis). The list is a
   * convenience, so any failure of the customer service is an empty list, never a failed Home.
   */
  private async suggestionsOf(session: Session) {
    try {
      const found = await this.backend.get<ContactSuggestionDTO[]>(
        'customer',
        '/customers/me/suggestions',
        { token: session.accessToken },
      );
      return await Promise.all(
        found.map(async ({ customerId, name, isContact }) => ({
          ref: await this.suggestionTokens.issue(customerId, name, session.id),
          intentRef: await this.suggestionTokens.intentRef(session.email, customerId),
          name,
          isContact,
        })),
      );
    } catch {
      return [];
    }
  }

  @Get('statement')
  async statement(@CurrentSession() session: Session, @Query('cursor') cursor?: unknown) {
    const options = { token: session.accessToken };
    const account = await this.backend.get<AccountDTO>('accounts', '/accounts/me', options);
    let query = '';
    if (cursor !== undefined && cursor !== '') {
      if (typeof cursor !== 'string' || cursor.length > MAX_CURSOR_LENGTH) {
        throw new BadRequestException({ code: 'invalid_cursor', message: 'Cursor inválido.' });
      }
      query = `?cursor=${encodeURIComponent(cursor)}`;
    }
    const page =
      (await orNull(
        this.backend.get<StatementDTO>(
          'statement',
          `/accounts/${account.id}/statement${query}`,
          options,
        ),
      )) ?? EMPTY_STATEMENT;
    return { entries: page.entries.map(toEntryView), nextCursor: page.nextCursor ?? null };
  }
}
