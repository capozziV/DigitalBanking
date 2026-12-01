import { afterEach, describe, expect, it, vi } from 'vitest';

const calls: string[] = [];

vi.mock('@/lib/session', () => ({
  load: vi.fn(() => {
    calls.push('load');
    return Promise.resolve();
  }),
}));
vi.mock('react-dom/client', () => ({
  createRoot: vi.fn(() => ({ render: () => calls.push('render') })),
}));
vi.mock('@/app', () => ({ App: () => null }));

describe('main', () => {
  afterEach(() => {
    calls.length = 0;
    document.body.innerHTML = '';
  });

  it('starts loading the session before the first render, alongside the screen chunks', async () => {
    document.body.innerHTML = '<div id="root"></div>';
    await import('@/main');
    expect(calls).toEqual(['load', 'render']);
  });
});
