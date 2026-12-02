import {
  BadRequestException,
  Body,
  Controller,
  Get,
  Headers,
  Inject,
  NotFoundException,
  Param,
  Post,
  Query,
  UnprocessableEntityException,
  UseGuards,
} from '@nestjs/common';
import { BackendClient, BackendProblemError } from '../backend/backend-client.js';
import { CurrentSession, SessionGuard } from '../session/session.guard.js';
import type { Session } from '../session/session.service.js';
import type { Logger } from 'pino';
import { LOGGER } from '../observability/logger.js';
import { annotateTransfer } from '../observability/otel.js';
import { readContactName, type ContactDTO } from './contacts.js';
import { normalizePhone } from './phone.js';
import { RecipientTokenService, type RecipientOrigin } from './recipient-token.js';
import { SuggestionTokenService } from './suggestion-token.js';
import { UUID, isNotFound, type AccountDTO, type CustomerDTO, type TransferDTO } from './views.js';

const MAX_IDEMPOTENCY_KEY_LENGTH = 255;

/**
 * Every `Transfer.failureReason` with something to tell the customer; the others are a raw type or status of accounts
 * and get the generic text. Only the source's owner reads a transfer, and only a debit is refused by a block.
 */
const REASONS: ReadonlyMap<string, string> = new Map([
  ['daily-limit-exceeded', 'Você atingiu o limite diário de transferências.'],
  ['daily-limit-unavailable', 'Não foi possível conferir o limite diário agora. Tente de novo.'],
  ['insufficient-available-balance', 'Saldo insuficiente para esta transferência.'],
  // Always FAILED: the debit was looked up and is not in the ledger.
  ['debit-not-confirmed', 'Não foi possível confirmar o débito. Nenhum valor saiu da sua conta.'],
  ['account-blocked', 'Sua conta está bloqueada e não pode enviar transferências.'],
  ['account-closed', 'Uma das contas está encerrada.'],
  ['account-not-found', 'Uma das contas não foi encontrada.'],
  ['credit-not-confirmed', 'Não foi possível confirmar o crédito na conta de destino.'],
]);
/** 422 problems of the transfers service that carry the id of the FAILED transfer. */
const REFUSAL_TYPES = new Set([
  '/problems/transfer-failed',
  '/problems/insufficient-available-balance',
]);
const GENERIC_REASON = 'A transferência não pôde ser concluída.';
/** A debit confirmed after the deadline is returned without a recorded reason. */
const RETURNED_WITHOUT_REASON =
  'A transferência não pôde ser concluída e o valor voltou para a sua conta.';

/** The name of `saveContact: { name }`, or null when the customer did not ask to save the contact. */
function readSaveContactName(saveContact: unknown): string | null {
  if (saveContact === undefined || saveContact === null || saveContact === false) return null;
  return readContactName((saveContact as { name?: unknown }).name);
}

function reasonOf(status: string, code: string | null): string | null {
  if (code !== null) return REASONS.get(code) ?? GENERIC_REASON;
  return status === 'COMPENSATED' ? RETURNED_WITHOUT_REASON : null;
}

interface RecipientLookupDTO {
  customerId: string;
  fullName: string;
}

/** "Transferir": find the recipient by phone, send, follow the status. */
@Controller('transfers')
@UseGuards(SessionGuard)
export class TransfersController {
  constructor(
    private readonly backend: BackendClient,
    private readonly tokens: RecipientTokenService,
    private readonly suggestionTokens: SuggestionTokenService,
    @Inject(LOGGER) private readonly logger: Logger,
  ) {}

  // Declared before `:id` so that "recipient" is not read as an id.
  @Get('recipient')
  async recipient(
    @CurrentSession() session: Session,
    @Query('phone') phone?: unknown,
    @Query('suggestion') suggestion?: unknown,
  ) {
    return suggestion !== undefined
      ? this.recipientBySuggestion(session, suggestion)
      : this.recipientByPhone(session, phone);
  }

  private async recipientByPhone(session: Session, phone: unknown) {
    const e164 = normalizePhone(phone);
    const options = { token: session.accessToken };
    const [found, me, contacts] = await Promise.all([
      this.backend
        .get<RecipientLookupDTO>(
          'customer',
          `/customers/lookup?phone=${encodeURIComponent(e164)}`,
          options,
        )
        .catch((error: unknown) => {
          if (isNotFound(error)) {
            throw new NotFoundException({
              code: 'recipient_not_found',
              message: 'Não encontramos ninguém com esse telefone.',
            });
          }
          throw error;
        }),
      this.backend.get<CustomerDTO>('customer', '/customers/me', options),
      this.contactsOf(session),
    ]);
    if (found.customerId === me.id) {
      throw new UnprocessableEntityException({
        code: 'self_transfer',
        message: 'Não é possível transferir para você mesmo.',
      });
    }
    return this.issueRecipient(
      session,
      found.customerId,
      found.fullName,
      contacts,
      'Este telefone não tem conta para receber.',
      'phone',
    );
  }

  /** The customer behind a suggestion's `ref` replaces the phone lookup; everything after it is the same. */
  private async recipientBySuggestion(session: Session, ref: unknown) {
    const [suggestion, contacts] = await Promise.all([
      this.suggestionTokens.resolve(ref, session.id),
      this.contactsOf(session),
    ]);
    if (!suggestion) {
      throw new BadRequestException({
        code: 'invalid_suggestion',
        message: 'Sugestão expirada. Volte ao início e escolha de novo.',
      });
    }
    return this.issueRecipient(
      session,
      suggestion.customerId,
      suggestion.name,
      contacts,
      'Esta pessoa não tem conta aberta para receber.',
      'suggestion',
    );
  }

  private async issueRecipient(
    session: Session,
    customerId: string,
    name: string,
    contacts: ContactDTO[],
    noAccountMessage: string,
    origin: RecipientOrigin,
  ) {
    const account = await this.backend
      .get<{ accountId: string }>(
        'accounts',
        `/accounts/recipient?customerId=${encodeURIComponent(customerId)}`,
        { token: session.accessToken },
      )
      .catch((error: unknown) => {
        if (isNotFound(error)) {
          throw new NotFoundException({
            code: 'recipient_without_account',
            message: noAccountMessage,
          });
        }
        throw error;
      });
    const isContact = contacts.some((contact) => contact.recipientCustomerId === customerId);
    return {
      recipientName: name,
      recipientToken: await this.tokens.issue(
        account.accountId,
        name,
        session.id,
        customerId,
        origin,
      ),
      isContact,
      // Only a person looked up by the typed phone may be saved: a contact shows the phone, a suggestion must not leak it.
      canSaveContact: origin === 'phone' && !isContact,
    };
  }

  /** Whether the customer already saved the person is a convenience: unreadable contacts count as none. */
  private contactsOf(session: Session): Promise<ContactDTO[]> {
    return this.backend
      .get<ContactDTO[]>('customer', '/customers/me/contacts', { token: session.accessToken })
      .catch(() => []);
  }

  /** Saves the recipient as a contact; the transfer is already created, so a failure only becomes `false`. */
  private async saveContact(
    session: Session,
    recipientCustomerId: string | null,
    name: string,
  ): Promise<boolean> {
    if (recipientCustomerId === null) return false;
    try {
      await this.backend.post<ContactDTO>(
        'customer',
        '/customers/me/contacts',
        { recipientCustomerId, name },
        { token: session.accessToken },
      );
      return true;
    } catch (error) {
      this.logger.warn(
        { error: error instanceof Error ? error.message : typeof error },
        'could not save the contact after the transfer',
      );
      return false;
    }
  }

  @Post()
  async create(
    @CurrentSession() session: Session,
    @Body() body: Record<string, unknown> | undefined,
    @Headers('idempotency-key') idempotencyKey?: string,
  ) {
    if (
      typeof idempotencyKey !== 'string' ||
      idempotencyKey.trim() === '' ||
      idempotencyKey.length > MAX_IDEMPOTENCY_KEY_LENGTH
    ) {
      throw new BadRequestException({
        code: 'idempotency_key_required',
        message: 'Chave de idempotência ausente ou inválida.',
      });
    }
    const amount = body?.['amount'];
    if (typeof amount !== 'number' || !Number.isSafeInteger(amount) || amount <= 0) {
      throw new BadRequestException({
        code: 'invalid_amount',
        message: 'Informe um valor maior que zero.',
      });
    }
    const contactName = readSaveContactName(body?.['saveContact']);
    const recipient = await this.tokens.resolveRecipient(body?.['recipientToken'], session.id);
    if (!recipient) {
      throw new BadRequestException({
        code: 'invalid_recipient',
        message: 'Destinatário expirado. Busque o telefone de novo.',
      });
    }
    if (contactName !== null && recipient.origin !== 'phone') {
      throw new BadRequestException({
        code: 'contact_not_allowed',
        message: 'Para salvar como contato, busque a pessoa pelo telefone.',
      });
    }
    const destinationAccountId = recipient.accountId;
    const options = { token: session.accessToken };
    const source = await this.backend.get<AccountDTO>('accounts', '/accounts/me', options);
    if (source.id === destinationAccountId) {
      throw new UnprocessableEntityException({
        code: 'self_transfer',
        message: 'Não é possível transferir para você mesmo.',
      });
    }
    try {
      const transfer = await this.backend.post<TransferDTO>(
        'transfers',
        '/transfers',
        { sourceAccountId: source.id, destinationAccountId, amount },
        { ...options, idempotencyKey },
      );
      annotateTransfer(transfer.id);
      return {
        id: transfer.id,
        status: transfer.status,
        ...(contactName === null
          ? {}
          : {
              contactSaved: await this.saveContact(
                session,
                recipient.recipientCustomerId,
                contactName,
              ),
            }),
      };
    } catch (error) {
      // The saga refused it before taking any money (e.g. daily limit): the service answers 422 with the id of the
      // FAILED transfer. The screen follows it like any other, and shows the reason of the status.
      if (
        error instanceof BackendProblemError &&
        error.status === 422 &&
        REFUSAL_TYPES.has(error.problem.type ?? '') &&
        typeof error.problem['transferId'] === 'string' &&
        UUID.test(error.problem['transferId'])
      ) {
        annotateTransfer(error.problem['transferId']);
        return {
          id: error.problem['transferId'],
          status: 'FAILED',
          ...(contactName === null ? {} : { contactSaved: false }),
        };
      }
      throw error;
    }
  }

  @Get(':id')
  async status(@CurrentSession() session: Session, @Param('id') id: string) {
    if (!UUID.test(id)) {
      throw new BadRequestException({ code: 'invalid_id', message: 'Transferência inválida.' });
    }
    const transfer = await this.backend.get<TransferDTO>('transfers', `/transfers/${id}`, {
      token: session.accessToken,
    });
    const code = transfer.failureReason ?? null;
    return {
      id: transfer.id,
      status: transfer.status,
      reason: reasonOf(transfer.status, code),
      reasonCode: code,
    };
  }
}
