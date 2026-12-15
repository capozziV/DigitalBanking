import {
  BadRequestException,
  NotFoundException,
  UnprocessableEntityException,
} from '@nestjs/common';
import { BackendProblemError } from '../backend/backend-client.js';

export const MAX_CONTACT_NAME_LENGTH = 40;

/** A contact as the `customer` service answers it; `recipientCustomerId` never goes further than the BFF. */
export interface ContactDTO {
  id: string;
  recipientCustomerId: string;
  name: string;
  recipientName: string;
  phone: string;
}

export interface ContactSuggestionDTO {
  customerId: string;
  name: string;
  isContact: boolean;
}

/** The contact as the screens see it: its own id, the name the customer gave and the phone they typed. */
export function toContactView(contact: ContactDTO) {
  return { id: contact.id, name: contact.name, phone: contact.phone };
}

function invalidContactName(): BadRequestException {
  return new BadRequestException({
    code: 'invalid_contact_name',
    message: `Informe um nome de 1 a ${MAX_CONTACT_NAME_LENGTH} caracteres.`,
  });
}

/** The trimmed name, 1 to 40 characters, or a 400. */
export function readContactName(name: unknown): string {
  if (typeof name !== 'string') throw invalidContactName();
  const trimmed = name.trim();
  if (trimmed === '' || trimmed.length > MAX_CONTACT_NAME_LENGTH) throw invalidContactName();
  return trimmed;
}

const INVALID_RECIPIENT_MESSAGES: ReadonlyMap<string, string> = new Map([
  ['self', 'Você não pode salvar você mesmo como contato.'],
  ['no_open_account', 'Essa pessoa não tem conta aberta para ser salva como contato.'],
]);

/** Turns the refusals of the contact routes of the `customer` service into `{ code, message }`; anything else goes on. */
export function mapContactError(error: unknown): unknown {
  if (!(error instanceof BackendProblemError)) return error;
  switch (error.problem.type) {
    case '/problems/contact-not-found':
      return new NotFoundException({
        code: 'contact_not_found',
        message: 'Contato não encontrado.',
      });
    case '/problems/contact-limit-reached':
      return new UnprocessableEntityException({
        code: 'contact_limit_reached',
        message: 'Você atingiu o limite de 100 contatos. Apague algum para salvar outro.',
      });
    case '/problems/invalid-contact-recipient':
      return new UnprocessableEntityException({
        code: 'invalid_contact_recipient',
        message:
          INVALID_RECIPIENT_MESSAGES.get(String(error.problem['reason'])) ??
          'Não é possível salvar essa pessoa como contato.',
      });
    case '/problems/validation-error':
      return invalidContactName();
    default:
      return error;
  }
}
