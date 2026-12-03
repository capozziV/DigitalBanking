import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Route, Routes, useLocation } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { FakeBff } from '@/lib/test-support';
import { fakeSession } from '@/test/fake-session';
import { renderWithProviders } from '@/test/render';
import { ContactsPage } from './ContactsPage';

vi.mock('@/lib/session', async () => (await import('@/test/fake-session')).fakeSessionModule());

const ana = { id: 'c1', name: 'Ana da padaria', phone: '+5511987654321' };
const bruno = { id: 'c2', name: 'Bruno', phone: '+5521912345678' };

function Probe() {
  const location = useLocation();
  return <p data-testid="where">{`${location.pathname} ${JSON.stringify(location.state)}`}</p>;
}

const user = () => userEvent.setup({ delay: null });

describe('ContactsPage', () => {
  let bff: FakeBff;
  beforeEach(() => {
    vi.stubGlobal('matchMedia', () => ({
      matches: true,
      addEventListener: () => undefined,
      removeEventListener: () => undefined,
    }));
    bff = new FakeBff().install();
    fakeSession.reset();
    fakeSession.customer();
  });
  afterEach(() => vi.unstubAllGlobals());

  const open = async (contacts = [ana, bruno]) => {
    renderWithProviders(
      <Routes>
        <Route path="/contatos" element={<ContactsPage />} />
        <Route path="/transferir" element={<Probe />} />
      </Routes>,
      { route: '/contatos' },
    );
    await waitFor(() => expect(bff.pending('/bff/contacts')).toHaveLength(1));
    bff.only('/bff/contacts').respond(200, { contacts });
    await screen.findByText(contacts[0]?.name ?? 'Nenhum contato ainda.');
  };

  it('lists the contacts with the name and the phone as typed', async () => {
    await open();
    expect(screen.getByRole('heading', { name: 'Contatos' })).toBeVisible();
    expect(screen.getByText('Ana da padaria')).toBeVisible();
    expect(screen.getByText('(11) 98765-4321')).toBeVisible();
    expect(screen.getByText('(21) 91234-5678')).toBeVisible();
  });

  it('tells how a contact is made when the list is empty', async () => {
    await open([]);
    expect(screen.getByText('Nenhum contato ainda.')).toBeVisible();
    expect(screen.getByText(/Salvar como contato/)).toBeVisible();
  });

  it('offers a retry when the list cannot be loaded', async () => {
    renderWithProviders(<ContactsPage />, { route: '/contatos' });
    await waitFor(() => expect(bff.pending('/bff/contacts')).toHaveLength(1));
    bff.only('/bff/contacts').respond(503, { code: 'unavailable', message: 'x' });
    await user().click(await screen.findByRole('button', { name: 'Tentar de novo' }));
    await waitFor(() => expect(bff.pending('/bff/contacts')).toHaveLength(1));
  });

  it('opens Transferir with the phone of the contact', async () => {
    await open();
    await user().click(screen.getByRole('button', { name: 'Transferir para Ana da padaria' }));
    expect(await screen.findByTestId('where')).toHaveTextContent(
      '/transferir {"phone":"11987654321"}',
    );
  });

  describe('rename', () => {
    const startRename = async () => {
      await open();
      await user().click(screen.getByRole('button', { name: 'Editar nome de Ana da padaria' }));
      return screen.getByRole('dialog', { name: 'Editar contato' });
    };

    it('sends the trimmed name and shows it in the list', async () => {
      const dialog = await startRename();
      const input = within(dialog).getByLabelText('Nome do contato');
      expect(input).toHaveValue('Ana da padaria');
      await user().clear(input);
      await user().type(input, '  Ana Souza  ');
      await user().click(within(dialog).getByRole('button', { name: 'Salvar' }));
      const call = bff.only('/bff/contacts/c1');
      expect(call.method).toBe('PATCH');
      expect(call.body).toEqual({ name: 'Ana Souza' });
      call.respond(200, { ...ana, name: 'Ana Souza' });
      await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
      expect(screen.getByText('Ana Souza')).toBeVisible();
    });

    it.each([
      ['empty', '   '],
      ['over 40 characters', 'a'.repeat(41)],
    ])('does not send a name that is %s', async (_label, typed) => {
      const dialog = await startRename();
      const input = within(dialog).getByLabelText('Nome do contato');
      await user().clear(input);
      await user().type(input, typed);
      expect(within(dialog).getByRole('button', { name: 'Salvar' })).toBeDisabled();
      expect(bff.pending('/bff/contacts/c1')).toHaveLength(0);
    });

    it('shows the BFF message and keeps the dialog when saving fails', async () => {
      const dialog = await startRename();
      const input = within(dialog).getByLabelText('Nome do contato');
      await user().type(input, ' 2');
      await user().click(within(dialog).getByRole('button', { name: 'Salvar' }));
      bff.only('/bff/contacts/c1').respond(404, {
        code: 'contact_not_found',
        message: 'Contato não encontrado.',
      });
      expect(await within(dialog).findByRole('alert')).toHaveTextContent('Contato não encontrado.');
    });
  });

  describe('delete', () => {
    const startDelete = async () => {
      await open();
      await user().click(screen.getByRole('button', { name: 'Apagar Ana da padaria' }));
      return screen.getByRole('dialog', { name: 'Apagar contato' });
    };

    it('asks for confirmation and sends nothing when cancelled', async () => {
      const dialog = await startDelete();
      expect(dialog).toHaveTextContent('Ana da padaria');
      await user().click(within(dialog).getByRole('button', { name: 'Cancelar' }));
      expect(screen.queryByRole('dialog')).toBeNull();
      expect(bff.pending('/bff/contacts/c1')).toHaveLength(0);
      expect(screen.getByText('Ana da padaria')).toBeVisible();
    });

    it('deletes after the confirmation and removes the contact from the list', async () => {
      const dialog = await startDelete();
      await user().click(within(dialog).getByRole('button', { name: 'Apagar' }));
      const call = bff.only('/bff/contacts/c1');
      expect(call.method).toBe('DELETE');
      call.respond(204);
      await waitFor(() => expect(screen.queryByText('Ana da padaria')).toBeNull());
      expect(screen.getByText('Bruno')).toBeVisible();
    });
  });
});
