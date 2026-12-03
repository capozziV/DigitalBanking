import { act, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { FakeBff } from '@/lib/test-support';
import { fakeSession } from '@/test/fake-session';
import { renderRoutes } from '@/test/render-routes';

vi.mock('@/lib/session', async () => (await import('@/test/fake-session')).fakeSessionModule());

const INNER: [string, string][] = [
  ['/extrato', 'Extrato'],
  ['/notificacoes', 'Notificações'],
  ['/minha-conta', 'Minha conta'],
];

describe('back arrow', () => {
  beforeEach(() => {
    new FakeBff().install();
    fakeSession.reset();
    fakeSession.customer();
  });
  afterEach(() => vi.unstubAllGlobals());

  it.each(INNER)('%s has the arrow, above the title', async (path, title) => {
    renderRoutes(path);
    const heading = await screen.findByRole('heading', { level: 1, name: title });
    const arrow = screen.getByRole('button', { name: 'Voltar' });
    expect(arrow.compareDocumentPosition(heading) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
  });

  it('Início has no arrow', async () => {
    renderRoutes('/inicio');
    await screen.findByRole('heading', { level: 1, name: 'Início' });
    expect(screen.queryByRole('button', { name: /^Voltar/ })).not.toBeInTheDocument();
  });

  it('goes back to the previous screen of the history', async () => {
    const { router } = renderRoutes('/notificacoes');
    await screen.findByRole('heading', { level: 1, name: 'Notificações' });
    await act(() => router.navigate('/extrato'));
    await screen.findByRole('heading', { level: 1, name: 'Extrato' });
    await userEvent.setup().click(screen.getByRole('button', { name: 'Voltar' }));
    await waitFor(() => expect(router.state.location.pathname).toBe('/notificacoes'));
    expect(router.state.historyAction).toBe('POP');
  });

  it('goes to Início when the app has no history yet', async () => {
    const { router } = renderRoutes('/minha-conta');
    await screen.findByRole('heading', { level: 1, name: 'Minha conta' });
    await userEvent.setup().click(screen.getByRole('button', { name: 'Voltar' }));
    await waitFor(() => expect(router.state.location.pathname).toBe('/inicio'));
  });

  it('goes to Início when the first screen came from a redirect', async () => {
    const { router } = renderRoutes('/avisos');
    await screen.findByRole('heading', { level: 1, name: 'Notificações' });
    expect(router.state.location.pathname).toBe('/notificacoes');
    await userEvent.setup().click(screen.getByRole('button', { name: 'Voltar' }));
    await waitFor(() => expect(router.state.location.pathname).toBe('/inicio'));
  });

  it('goes to Início after the browser went back two entries to the first screen', async () => {
    const { router } = renderRoutes('/notificacoes');
    await screen.findByRole('heading', { level: 1, name: 'Notificações' });
    await act(() => router.navigate('/extrato'));
    await screen.findByRole('heading', { level: 1, name: 'Extrato' });
    await act(() => router.navigate('/minha-conta'));
    await screen.findByRole('heading', { level: 1, name: 'Minha conta' });
    await act(() => router.navigate(-2));
    await screen.findByRole('heading', { level: 1, name: 'Notificações' });
    await userEvent.setup().click(screen.getByRole('button', { name: 'Voltar' }));
    await waitFor(() => expect(router.state.location.pathname).toBe('/inicio'));
  });
});
