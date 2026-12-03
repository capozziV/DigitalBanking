import { act, screen } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fakeSession } from '@/test/fake-session';
import { renderRoutes } from '@/test/render-routes';

vi.mock('@/lib/session', async () => (await import('@/test/fake-session')).fakeSessionModule());

describe('renderRoutes', () => {
  beforeEach(() => {
    fakeSession.reset();
    fakeSession.visitor();
  });

  it('reports a new navigation to the same address, but not the loading states of a lazy route', async () => {
    const visited: string[] = [];
    const { router } = renderRoutes('/indisponivel', (path) => visited.push(path));
    await screen.findByRole('button', { name: 'Tentar de novo' });
    expect(visited).toEqual([]);
    await act(() => router.navigate('/indisponivel'));
    expect(visited).toEqual(['/indisponivel']);
  });
});
