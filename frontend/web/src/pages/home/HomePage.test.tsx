import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { AccountSummary, Entry } from '@/lib/api-types';
import { FakeBff } from '@/lib/test-support';
import { fakeSession } from '@/test/fake-session';
import { renderWithProviders } from '@/test/render';
import { Route, Routes, useLocation } from 'react-router';
import { HomePage } from './HomePage';

function LocationProbe() {
  const location = useLocation();
  return <p data-testid="where">{`${location.pathname} ${JSON.stringify(location.state)}`}</p>;
}

vi.mock('@/lib/session', async () => (await import('@/test/fake-session')).fakeSessionModule());

const account: AccountSummary = {
  type: 'GOLD',
  status: 'ACTIVE',
  balance: 482015,
  overdraftLimit: 200000,
  availableBalance: 682015,
};

const entry = (
  id: string,
  kind: 'CREDIT' | 'DEBIT',
  amount: number,
  description: string,
): Entry => ({
  id,
  kind,
  amount,
  description,
  balanceAfter: 1000,
  createdAt: '2026-11-19T12:00:00Z',
});

describe('HomePage', () => {
  let bff: FakeBff;
  beforeEach(() => {
    // Reduced motion: the balance shows at once instead of counting up.
    vi.stubGlobal('matchMedia', () => ({
      matches: true,
      addEventListener: () => undefined,
      removeEventListener: () => undefined,
    }));
    bff = new FakeBff().install();
    fakeSession.reset();
    fakeSession.customer({
      customer: { name: 'Vitor Capozzi', email: 'v@example.com', phone: '11987654321' },
      account,
    });
  });
  afterEach(() => vi.unstubAllGlobals());

  const open = async () => {
    renderWithProviders(<HomePage />);
    await waitFor(() => expect(bff.pending('/bff/home')).toHaveLength(1));
  };

  it.each([[''], ['   ']])('never greets with an empty name (%j)', async (name) => {
    fakeSession.customer({
      customer: { name, email: 'v@example.com', phone: '11987654321' },
      account,
    });
    await open();
    bff.only('/bff/home').respond(200, { account, dailyLimit: null, latestEntries: [] });
    expect(await screen.findByText('Olá')).toBeInTheDocument();
    expect(screen.queryByText(/Olá,/)).not.toBeInTheDocument();
  });

  it('shows the balance, the card of the account type, the daily limit and the latest entries', async () => {
    await open();
    bff.only('/bff/home').respond(200, {
      account,
      dailyLimit: { limit: 500000, used: 120000, available: 380000 },
      latestEntries: [
        entry('1', 'CREDIT', 100000, 'Transferência recebida'),
        entry('2', 'DEBIT', 30000, 'Transferência enviada'),
      ],
    });
    expect(await screen.findByTestId('balance')).toBeInTheDocument();
    expect(screen.getByText('Olá, Vitor')).toBeInTheDocument();
    // The balance is the highlight; the available balance (with the overdraft) is a line below.
    expect(screen.getByText('Saldo', { selector: 'span' })).toBeInTheDocument();
    expect(screen.getByTestId('balance')).toHaveTextContent(/^R\$\s4\.820,15$/);
    expect(screen.getByTestId('available-balance')).toHaveTextContent(
      /^Conta Gold · Saldo disponível R\$\s6\.820,15$/,
    );
    expect(screen.getByRole('img', { name: 'Cartão Gold' })).toBeInTheDocument();
    expect(screen.getByText(/R\$\s1\.200,00 de R\$\s5\.000,00/)).toBeInTheDocument();
    expect(screen.getAllByRole('listitem')).toHaveLength(2);
    expect(screen.getByRole('link', { name: 'Transferir' })).toHaveAttribute('href', '/transferir');
    expect(screen.getByRole('link', { name: 'Extrato' })).toHaveAttribute('href', '/extrato');
  });

  describe('suggestions', () => {
    const suggestions = [
      { ref: 'ref-ana', intentRef: 'intent-ana', name: 'Ana Souza', isContact: false },
      { ref: 'ref-bia', intentRef: 'intent-bia', name: 'Bia Lima', isContact: true },
    ];
    const home = { account, dailyLimit: null, latestEntries: [] };

    it('shows only the name of who the customer sent money to, and opens Transferir by the ref', async () => {
      const user = userEvent.setup();
      renderWithProviders(
        <Routes>
          <Route path="/" element={<HomePage />} />
          <Route path="/transferir" element={<LocationProbe />} />
        </Routes>,
      );
      await waitFor(() => expect(bff.pending('/bff/home')).toHaveLength(1));
      bff.only('/bff/home').respond(200, { ...home, suggestions });
      expect(await screen.findByRole('heading', { name: 'Enviar de novo' })).toBeVisible();
      expect(screen.getByRole('button', { name: 'Transferir para Bia Lima' })).toBeVisible();
      await user.click(screen.getByRole('button', { name: 'Transferir para Ana Souza' }));
      expect(await screen.findByTestId('where')).toHaveTextContent(
        '/transferir {"suggestion":"ref-ana","intentRef":"intent-ana"}',
      );
    });

    it('does not show the section without suggestions, or when the BFF omits them', async () => {
      await open();
      bff.only('/bff/home').respond(200, { ...home, suggestions: [] });
      await screen.findByTestId('balance');
      expect(screen.queryByRole('heading', { name: 'Enviar de novo' })).toBeNull();
    });

    it('never puts the ref in the page text', async () => {
      await open();
      bff.only('/bff/home').respond(200, { ...home, suggestions });
      await screen.findByRole('heading', { name: 'Enviar de novo' });
      expect(document.body.textContent).not.toContain('ref-ana');
    });
  });

  it('highlights a negative balance as it is, with the available balance below', async () => {
    await open();
    bff.only('/bff/home').respond(200, {
      account: { ...account, balance: -50000, availableBalance: 150000 },
      dailyLimit: null,
      latestEntries: [],
    });
    expect(await screen.findByTestId('balance')).toHaveTextContent(/^-R\$\s500,00$/);
    expect(screen.getByTestId('available-balance')).toHaveTextContent(
      /Saldo disponível R\$\s1\.500,00$/,
    );
  });

  it('keeps the phone grid inside the screen width (one shrinkable column below desktop)', async () => {
    await open();
    bff.only('/bff/home').respond(200, { account, dailyLimit: null, latestEntries: [] });
    const grid = (await screen.findByTestId('balance')).closest('.grid');
    // An implicit auto column grows to the card's min-content and pushes the page sideways.
    expect(grid).toHaveClass('grid-cols-1', 'lg:grid-cols-12', 'lg:gap-4');
  });

  describe('desktop bands', () => {
    // The grid cell that holds a block: the direct child of the page grid.
    const span = (element: HTMLElement | null) => element?.closest('.grid > *');
    const withData = async (suggestions: unknown[], dailyLimit: unknown) => {
      await open();
      bff.only('/bff/home').respond(200, {
        account,
        dailyLimit,
        suggestions,
        latestEntries: [entry('1', 'CREDIT', 100000, 'Transferência recebida')],
      });
      await screen.findByTestId('balance');
    };
    const limit = { limit: 500000, used: 120000, available: 380000 };
    const suggestion = { ref: 'r1', name: 'Ana', intentRef: 'i1' };

    it('lays the blocks in bands: balance 8 and card 4, limit 4 and suggestions 8, entries 12', async () => {
      await withData([suggestion], limit);
      expect(span(screen.getByTestId('balance'))).toHaveClass('lg:col-span-8');
      expect(span(screen.getByRole('img', { name: 'Cartão Gold' }))).toHaveClass('lg:col-span-4');
      expect(span(screen.getByRole('progressbar'))).toHaveClass('lg:col-span-4');
      expect(span(screen.getByRole('heading', { name: 'Enviar de novo' }))).toHaveClass(
        'lg:col-span-8',
      );
      expect(span(screen.getByRole('heading', { name: 'Últimos lançamentos' }))).toHaveClass(
        'lg:col-span-12',
      );
    });

    it('keeps the phone order of the blocks', async () => {
      await withData([suggestion], limit);
      const grid = screen.getByTestId('balance').closest('.grid');
      const blocks = [
        screen.getByTestId('balance'),
        screen.getByRole('img', { name: 'Cartão Gold' }),
        screen.getByRole('progressbar'),
        screen.getByRole('heading', { name: 'Enviar de novo' }),
        screen.getByRole('heading', { name: 'Últimos lançamentos' }),
      ];
      expect(blocks.map((block) => Array.from(grid?.children ?? []).indexOf(span(block)!))).toEqual(
        [0, 1, 2, 3, 4],
      );
    });

    it('makes the card fill its column on desktop, which measures its own width', async () => {
      await withData([suggestion], limit);
      const card = screen.getByRole('img', { name: 'Cartão Gold' });
      // The card takes the column width through a container query (--card-width: 100cqw).
      expect(card).toHaveAttribute('data-fill-desktop', 'true');
      expect(span(card)).toHaveClass('lg:[container-type:inline-size]');
      expect(span(card)).not.toHaveClass('lg:justify-center');
    });

    it('lets the remaining block fill the band when the limit or the suggestions are missing', async () => {
      await withData([suggestion], null);
      expect(span(screen.getByRole('heading', { name: 'Enviar de novo' }))).toHaveClass(
        'lg:col-span-12',
      );
    });

    it('lets the limit fill its band alone when there are no suggestions', async () => {
      await withData([], limit);
      expect(span(screen.getByRole('progressbar'))).toHaveClass('lg:col-span-12');
    });
  });

  it('greets from the session while the home is loading, so nothing moves when it arrives', async () => {
    await open();
    expect(screen.getByText('Olá, Vitor')).toBeInTheDocument();
    // The placeholder takes the shape of the loaded grid (four blocks, two columns from 1024 px),
    // so the footer starts below the fold instead of jumping when the data arrives.
    const busy = document.querySelector('[aria-busy="true"]');
    expect(busy).toHaveClass('grid-cols-1', 'lg:grid-cols-12');
    expect(busy?.children).toHaveLength(5);
  });

  it('fills the limit bar in proportion to what was used', async () => {
    await open();
    bff.only('/bff/home').respond(200, {
      account,
      dailyLimit: { limit: 500000, used: 125000, available: 375000 },
      latestEntries: [],
    });
    const bar = await screen.findByRole('progressbar', { name: 'Limite diário usado' });
    expect(bar).toHaveAttribute('aria-valuenow', '25');
    expect(screen.getByTestId('limit-fill')).toHaveStyle({ width: '25%' });
  });

  it('home shows "Abrir conta" when account is null, without calling /bff/home, and opens it', async () => {
    const user = userEvent.setup();
    fakeSession.customer({ account: null });
    // Like the real store: after the reload the session has the new account.
    fakeSession.actions.loadMe.mockImplementationOnce(async () => {
      fakeSession.set({ account });
      // The store notifies React, which renders the account before loadMe's caller continues.
      await new Promise((resolve) => setTimeout(resolve, 20));
    });
    renderWithProviders(<HomePage />);
    const openButton = await screen.findByRole('button', { name: 'Abrir conta' });
    expect(screen.queryByTestId('balance')).not.toBeInTheDocument();
    expect(bff.pending('/bff/home')).toHaveLength(0);
    await user.click(openButton);
    await waitFor(() => expect(bff.pending('/bff/accounts')).toHaveLength(1));
    const call = bff.only('/bff/accounts');
    expect(call.method).toBe('POST');
    expect(call.body).toEqual({});
    call.respond(200, {});
    await waitFor(() => expect(fakeSession.actions.loadMe).toHaveBeenCalled());
    await waitFor(() => expect(bff.pending('/bff/home')).toHaveLength(1));
    // Let a second request, if the code makes one, show up before counting.
    await new Promise((resolve) => setTimeout(resolve, 50));
    // One GET only: the query starts by itself once the session has the account.
    expect(bff.calls.filter((c) => c.path === '/bff/home')).toHaveLength(1);
    bff.only('/bff/home').respond(200, {
      account: { ...account, balance: 10000, availableBalance: 10000, overdraftLimit: 0 },
      dailyLimit: { limit: 500000, used: 0, available: 500000 },
      latestEntries: [entry('1', 'CREDIT', 10000, 'Bônus de boas-vindas')],
    });
    expect(await screen.findByText('Bônus de boas-vindas')).toBeInTheDocument();
    expect(screen.getByTestId('balance')).toHaveTextContent(/^R\$\s100,00$/);
    // One GET only: the query starts by itself once the session has the account.
    expect(bff.calls.filter((c) => c.path === '/bff/home')).toHaveLength(1);
  });

  it('falls back to "Abrir conta" when /bff/home answers 404', async () => {
    await open();
    bff.only('/bff/home').respond(404, {});
    expect(await screen.findByText('Você ainda não tem conta')).toBeInTheDocument();
    expect(screen.queryByText(/Não foi possível carregar/)).not.toBeInTheDocument();
    expect(
      screen.getByText(
        'Abra uma conta para transferir. O bônus de boas-vindas vale só para a primeira conta.',
      ),
    ).toBeInTheDocument();
  });

  it('shows the message of a failed account opening', async () => {
    const user = userEvent.setup();
    fakeSession.customer({ account: null });
    renderWithProviders(<HomePage />);
    await user.click(await screen.findByRole('button', { name: 'Abrir conta' }));
    await waitFor(() => expect(bff.pending('/bff/accounts')).toHaveLength(1));
    bff.only('/bff/accounts').respond(422, { detail: 'Cliente bloqueado' });
    expect(await screen.findByRole('alert')).toHaveTextContent('Cliente bloqueado');
    expect(screen.getByRole('button', { name: 'Abrir conta' })).toBeEnabled();
  });

  it('shows a discreet notice with a retry when the load fails', async () => {
    const user = userEvent.setup();
    await open();
    bff.only('/bff/home').respond(503, {});
    expect(
      await screen.findByText(/Não foi possível carregar. Tente de novo./),
    ).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Tentar de novo' }));
    await waitFor(() => expect(bff.pending('/bff/home')).toHaveLength(1));
    bff.only('/bff/home').respond(200, { account: null, dailyLimit: null, latestEntries: [] });
    await waitFor(() =>
      expect(screen.queryByText(/Não foi possível carregar/)).not.toBeInTheDocument(),
    );
  });
});
