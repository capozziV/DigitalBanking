import {
  BadRequestException,
  Body,
  Controller,
  Delete,
  Get,
  HttpCode,
  Param,
  Patch,
  UseGuards,
} from '@nestjs/common';
import { BackendClient } from '../backend/backend-client.js';
import { CurrentSession, SessionGuard } from '../session/session.guard.js';
import type { Session } from '../session/session.service.js';
import { mapContactError, readContactName, toContactView, type ContactDTO } from './contacts.js';
import { UUID } from './views.js';

function readId(id: string): string {
  if (!UUID.test(id)) {
    throw new BadRequestException({ code: 'invalid_id', message: 'Contato inválido.' });
  }
  return id;
}

/** "Contatos": list, rename and delete. Saving happens in the transfer, where the customer already confirmed the person. */
@Controller('contacts')
@UseGuards(SessionGuard)
export class ContactsController {
  constructor(private readonly backend: BackendClient) {}

  @Get()
  async list(@CurrentSession() session: Session) {
    const contacts = await this.backend
      .get<ContactDTO[]>('customer', '/customers/me/contacts', { token: session.accessToken })
      .catch((error: unknown) => {
        throw mapContactError(error);
      });
    return { contacts: contacts.map(toContactView) };
  }

  @Patch(':id')
  async rename(
    @CurrentSession() session: Session,
    @Param('id') id: string,
    @Body() body: Record<string, unknown> | undefined,
  ) {
    const contactId = readId(id);
    const name = readContactName(body?.['name']);
    const contact = await this.backend
      .patch<ContactDTO>(
        'customer',
        `/customers/me/contacts/${contactId}`,
        { name },
        { token: session.accessToken },
      )
      .catch((error: unknown) => {
        throw mapContactError(error);
      });
    return toContactView(contact);
  }

  @Delete(':id')
  @HttpCode(204)
  async remove(@CurrentSession() session: Session, @Param('id') id: string): Promise<void> {
    await this.backend
      .delete('customer', `/customers/me/contacts/${readId(id)}`, { token: session.accessToken })
      .catch((error: unknown) => {
        throw mapContactError(error);
      });
  }
}
